package com.navis.bkacs.asr.model;

import android.os.SystemClock;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.LogMelFeatureExtractor;
import com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoder;
import com.navis.bkacs.asr.decoder.ZipformerEncoderInputPreparer;
import com.navis.bkacs.asr.perf.StreamingPerfTracker;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;
import com.navis.bkacs.modelbundle.AiHubIoContract;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Streaming inference engine using real ONNX transducer decoder with beam search.
 */
public class StreamingInferenceEngine {
    private static final int BEAM_SIZE = 5;
    private static final int FEATURE_CHUNK_FRAMES = 16;
    private static final int SAMPLES_PER_FEATURE_FRAME = 160;
    private static final int PARTIAL_RESUME_OVERLAP_STEPS = 16;
    
    private final AsrConfig.InferenceConfig config;
    private final boolean modelReady;
    
    private final LogMelFeatureExtractor featureExtractor;
    private final BeamSearchTransducerDecoder decoder;
    private final BpeTokenizer tokenizer;
    
    private long segmentStartMs = -1L;
    private long segmentEndMs = -1L;
    private List<Short> sampleBuffer;
    private List<float[]> featureBuffer;
    private BeamSearchTransducerDecoder.DecodeResult lastPartialResult;
    private DecodedTokensResult lastPartialDecodedTokens;
    private int lastPartialFeatureCount;
    private long lastPartialSegmentEndMs;
    private int lastDecodedTimeStep;
    private List<BeamSearchTransducerDecoder.DecodeCheckpoint> lastPartialCheckpoints;
    private StreamingPerfTracker perfTracker;
    private DecodeCallMetrics lastDecodeCallMetrics = DecodeCallMetrics.empty();
    
    public StreamingInferenceEngine(
            AsrConfig.InferenceConfig config,
            AsrConfig.ModelConfig modelConfig,
            ModelPathResolver.ResolvedModelPaths modelPaths,
            boolean modelReady,
            OnnxSessionManager sessionManager) throws OrtException, IOException {
        
        this.config = config;
        this.modelReady = modelReady;

        this.featureExtractor = new LogMelFeatureExtractor();
        
        if (modelReady) {
            OnnxModelInspector.ModelIoSpec ioSpec = OnnxModelInspector.inspect(
                    modelConfig.modelName,
                    sessionManager.getEncoderSession(),
                    sessionManager.getDecoderSession(),
                    sessionManager.getJoinerSession()
            );
            int fixedEncoderFrames = ZipformerEncoderInputPreparer.resolveFixedEncoderFrames(
                    modelPaths == null ? null : modelPaths.bundleManifest
            );
            AiHubIoContract encoderIoContract = modelPaths == null
                    ? AiHubIoContract.none()
                    : modelPaths.aiHubIoContract;
            
            this.decoder = new BeamSearchTransducerDecoder(
                    OrtEnvironment.getEnvironment(),
                    sessionManager.getEncoderSession(),
                    sessionManager.getDecoderSession(),
                    sessionManager.getJoinerSession(),
                    ioSpec,
                    BEAM_SIZE,
                    fixedEncoderFrames,
                    encoderIoContract,
                    config.enablePhase1
            );

            if (modelPaths == null || modelPaths.tokensPath == null || modelPaths.tokensPath.trim().isEmpty()) {
                throw new IOException("Resolved tokens path is missing for model: " + modelConfig.modelName);
            }
            this.tokenizer = BpeTokenizer.loadFromFile(modelPaths.tokensPath);
        } else {
            this.decoder = null;
            this.tokenizer = null;
        }
        
        resetSegment();
    }
    
    public void acceptAudioChunk(AudioFrame frame) {
        if (segmentStartMs < 0) {
            segmentStartMs = frame.captureTimeMs;
        }
        segmentEndMs = frame.captureTimeMs;
        
        for (short sample : frame.samples) {
            sampleBuffer.add(sample);
        }
        

        while (sampleBuffer.size() >= SAMPLES_PER_FEATURE_FRAME * FEATURE_CHUNK_FRAMES) {
            short[] chunk = new short[SAMPLES_PER_FEATURE_FRAME * FEATURE_CHUNK_FRAMES];
            for (int i = 0; i < chunk.length; i++) {
                chunk[i] = sampleBuffer.get(i);
            }
            sampleBuffer.subList(0, chunk.length).clear();

            float[][] features = featureExtractor.extract(chunk);
            Collections.addAll(featureBuffer, features);
            if (perfTracker != null) {
                perfTracker.recordFeatureFramesSeen(features.length);
            }
        }
    }

    private List<TokenTimestamp> computeTokenTimestamps(
            List<Integer> tokenIds,
            List<Integer> tokenTimeSteps,
            int totalTimeSteps,
            long segmentStartMs,
            long segmentEndMs
    ) {
        if (tokenTimeSteps == null || tokenTimeSteps.isEmpty()) {
            return Collections.emptyList();
        }

        List<TokenTimestamp> result = new ArrayList<>();
        long segmentDurationMs = (segmentStartMs >= 0 && segmentEndMs >= segmentStartMs)
                ? (segmentEndMs - segmentStartMs)
                : 0L;
        float msPerStep = totalTimeSteps > 0 && segmentDurationMs > 0
                ? (float) segmentDurationMs / totalTimeSteps
                : 10f;

        for (int i = 0; i < tokenTimeSteps.size(); i++) {
            int tokenId = (tokenIds != null && i < tokenIds.size()) ? tokenIds.get(i) : -1;
            String token = tokenizer.decode(Collections.singletonList(tokenId));
            int startStep = Math.max(0, tokenTimeSteps.get(i));

            int endStep;
            if (i + 1 < tokenTimeSteps.size()) {
                endStep = Math.max(startStep + 1, tokenTimeSteps.get(i + 1));
            } else {
                endStep = Math.max(startStep + 1, totalTimeSteps);
            }

            long startMs = Math.round(startStep * msPerStep);
            long endMs = Math.round(endStep * msPerStep);

            if (segmentDurationMs > 0) {
                startMs = Math.min(startMs, segmentDurationMs);
                endMs = Math.min(Math.max(endMs, startMs), segmentDurationMs);
            }

            result.add(new TokenTimestamp(token, startMs, endMs));
        }

        return result;
    }

    public DecodedTokensResult decodePartial() {
        long totalStartMs = SystemClock.elapsedRealtime();
        if (!modelReady || decoder == null) {
            lastDecodeCallMetrics = DecodeCallMetrics.empty();
            return new DecodedTokensResult(Collections.emptyList(), "Model not ready", Collections.emptyList());
        }

        if (featureBuffer.isEmpty()) {
            lastDecodeCallMetrics = DecodeCallMetrics.empty();
            return new DecodedTokensResult(Collections.emptyList(), "", Collections.emptyList());
        }

        if (canReuseLastPartialResult()) {
            if (perfTracker != null) {
                perfTracker.recordPartialReuseHit();
            }
            lastDecodeCallMetrics = DecodeCallMetrics.reused(SystemClock.elapsedRealtime() - totalStartMs);
            return lastPartialDecodedTokens == null
                    ? decodedTokensFrom(lastPartialResult)
                    : lastPartialDecodedTokens;
        }

        try {
            long featureMaterializeStartMs = SystemClock.elapsedRealtime();
            float[][] features = featureBuffer.toArray(new float[0][]);
            long featureMaterializeMs = SystemClock.elapsedRealtime() - featureMaterializeStartMs;

            long encoderRunStartMs = SystemClock.elapsedRealtime();
            decoder.encodeFeatures(features);
            long encoderRunMs = SystemClock.elapsedRealtime() - encoderRunStartMs;
            decoder.setDecodePolicy(
                    config.enablePhase3 ? config.partialDecodeMode : AsrConfig.InferenceConfig.PartialDecodeMode.BEAM,
                    config.enablePhase3 ? config.partialBeamSize : BEAM_SIZE,
                    config.enablePhase3
            );

            PartialDecodePlan plan = planPartialDecode(
                    config.enablePhase2,
                    featureBuffer.size(),
                    lastPartialFeatureCount,
                    lastPartialResult != null,
                    hasSavedCheckpoint(),
                    lastDecodedTimeStep,
                    PARTIAL_RESUME_OVERLAP_STEPS
            );
            boolean usedResumePath = false;
            boolean countedFallback = false;
            if (plan.action == PartialDecodeAction.RESUME_FROM_CHECKPOINT) {
                BeamSearchTransducerDecoder.DecodeCheckpoint checkpoint =
                        selectCheckpointAtOrBefore(lastPartialCheckpoints, plan.resumeStep);
                if (checkpoint != null) {
                    decoder.restoreCheckpoint(checkpoint);
                    usedResumePath = true;
                } else if (perfTracker != null) {
                    perfTracker.recordPartialFullDecodeFallback();
                    countedFallback = true;
                }
            } else if (plan.action == PartialDecodeAction.FULL_REDECODE
                    && lastPartialResult != null
                    && featureBuffer.size() > lastPartialFeatureCount
                    && perfTracker != null) {
                perfTracker.recordPartialFullDecodeFallback();
                countedFallback = true;
            }

            long decodeLoopStartMs = SystemClock.elapsedRealtime();
            while (decoder.decodeStep()) {
                // Continue decoding
            }
            long decodeLoopMs = SystemClock.elapsedRealtime() - decodeLoopStartMs;

            BeamSearchTransducerDecoder.DecodeResult partialResult = decoder.getPartialResult();
            BeamSearchTransducerDecoder.DecodePerfCounters counters = decoder.getLastPerfCounters();
            updatePartialDecodeProgress(partialResult);
            if (usedResumePath && perfTracker != null) {
                perfTracker.recordPartialResume(Math.max(0, counters.validEncoderSteps - counters.decodeSteps));
            } else if (!countedFallback
                    && plan.action == PartialDecodeAction.RESUME_FROM_CHECKPOINT
                    && perfTracker != null) {
                perfTracker.recordPartialFullDecodeFallback();
            }
            if (matchesPreviousPartial(partialResult)) {
                lastPartialResult = partialResult;
                lastDecodeCallMetrics = new DecodeCallMetrics(
                        counters.encoderInputFrames,
                        counters.validEncoderSteps,
                        counters.decodeSteps,
                        counters.decoderSessionRuns,
                        counters.joinerSessionRuns,
                        featureMaterializeMs,
                        encoderRunMs,
                        decodeLoopMs,
                        0L,
                        0L,
                        SystemClock.elapsedRealtime() - totalStartMs
                );
                recordPerfSample(lastDecodeCallMetrics);
                return lastPartialDecodedTokens == null
                        ? decodedTokensFrom(partialResult)
                        : lastPartialDecodedTokens;
            }

            TimedDecodedTokens timedDecoded = timedDecodedTokensFrom(partialResult);
            lastPartialResult = partialResult;
            lastPartialDecodedTokens = timedDecoded.decodedTokens;
            lastDecodeCallMetrics = new DecodeCallMetrics(
                    counters.encoderInputFrames,
                    counters.validEncoderSteps,
                    counters.decodeSteps,
                    counters.decoderSessionRuns,
                    counters.joinerSessionRuns,
                    featureMaterializeMs,
                    encoderRunMs,
                    decodeLoopMs,
                    timedDecoded.tokenDecodeMs,
                    timedDecoded.timestampMs,
                    SystemClock.elapsedRealtime() - totalStartMs
            );
            recordPerfSample(lastDecodeCallMetrics);
            return lastPartialDecodedTokens;

        } catch (OrtException | IllegalArgumentException e) {
            lastDecodeCallMetrics = DecodeCallMetrics.failed(SystemClock.elapsedRealtime() - totalStartMs);
            return new DecodedTokensResult(Collections.emptyList(), "Decode error: " + e.getMessage(), Collections.emptyList());
        }
    }
    
    public DecodedTokensResult finalizeSegment() {
        long totalStartMs = SystemClock.elapsedRealtime();
        if (!modelReady || decoder == null) {
            lastDecodeCallMetrics = DecodeCallMetrics.empty();
            return new DecodedTokensResult(Collections.emptyList(), "Model not ready", Collections.emptyList());
        }

        try {
            if (canReuseLastPartialResult()) {
                DecodedTokensResult cachedResult = lastPartialDecodedTokens == null
                        ? decodedTokensFrom(lastPartialResult)
                        : lastPartialDecodedTokens;
                lastDecodeCallMetrics = DecodeCallMetrics.reused(SystemClock.elapsedRealtime() - totalStartMs);
                resetSegment();
                return cachedResult;
            }

            if (!sampleBuffer.isEmpty()) {
                short[] remaining = new short[sampleBuffer.size()];
                for (int i = 0; i < remaining.length; i++) {
                    remaining[i] = sampleBuffer.get(i);
                }
                float[][] features = featureExtractor.extract(remaining);
                Collections.addAll(featureBuffer, features);
                if (perfTracker != null) {
                    perfTracker.recordFeatureFramesSeen(features.length);
                }
            }

            long featureMaterializeStartMs = SystemClock.elapsedRealtime();
            float[][] allFeatures = featureBuffer.toArray(new float[0][]);
            long featureMaterializeMs = SystemClock.elapsedRealtime() - featureMaterializeStartMs;

            long encoderRunStartMs = SystemClock.elapsedRealtime();
            decoder.encodeFeatures(allFeatures);
            long encoderRunMs = SystemClock.elapsedRealtime() - encoderRunStartMs;
            decoder.setDecodePolicy(
                    AsrConfig.InferenceConfig.PartialDecodeMode.BEAM,
                    config.enablePhase3 ? config.finalBeamSize : BEAM_SIZE,
                    false
            );

            long decodeLoopStartMs = SystemClock.elapsedRealtime();
            while (decoder.decodeStep()) {
                // Continue decoding
            }
            long decodeLoopMs = SystemClock.elapsedRealtime() - decodeLoopStartMs;

            BeamSearchTransducerDecoder.DecodeResult finalResult = decoder.finalizeDecode();
            BeamSearchTransducerDecoder.DecodePerfCounters counters = decoder.getLastPerfCounters();
            TimedDecodedTokens timedDecoded = timedDecodedTokensFrom(finalResult);
            DecodedTokensResult decoded = timedDecoded.decodedTokens;
            lastDecodeCallMetrics = new DecodeCallMetrics(
                    counters.encoderInputFrames,
                    counters.validEncoderSteps,
                    counters.decodeSteps,
                    counters.decoderSessionRuns,
                    counters.joinerSessionRuns,
                    featureMaterializeMs,
                    encoderRunMs,
                    decodeLoopMs,
                    timedDecoded.tokenDecodeMs,
                    timedDecoded.timestampMs,
                    SystemClock.elapsedRealtime() - totalStartMs
            );
            recordPerfSample(lastDecodeCallMetrics);

            resetSegment();
            return decoded;

        } catch (OrtException | IllegalArgumentException e) {
            lastDecodeCallMetrics = DecodeCallMetrics.failed(SystemClock.elapsedRealtime() - totalStartMs);
            return new DecodedTokensResult(Collections.emptyList(), "Decode error: " + e.getMessage(), Collections.emptyList());
        }
    }

    public boolean hasPartialWork(int minNewFeatureFrames) {
        if (!modelReady || featureBuffer == null || featureBuffer.isEmpty()) {
            return false;
        }
        int requiredFrames = Math.max(1, minNewFeatureFrames);
        if (lastPartialFeatureCount < 0) {
            return featureBuffer.size() >= requiredFrames;
        }
        return (featureBuffer.size() - lastPartialFeatureCount) >= requiredFrames;
    }

    private boolean canReuseLastPartialResult() {
        return lastPartialResult != null
                && featureBuffer != null
                && featureBuffer.size() == lastPartialFeatureCount
                && segmentEndMs >= 0L
                && lastPartialSegmentEndMs >= 0L
                && (segmentEndMs - lastPartialSegmentEndMs) <= 600L;
    }

    private boolean matchesPreviousPartial(BeamSearchTransducerDecoder.DecodeResult decodeResult) {
        return decodeResult != null
                && lastPartialResult != null
                && decodeResult.timeSteps == lastPartialResult.timeSteps
                && decodeResult.tokenIds.equals(lastPartialResult.tokenIds)
                && decodeResult.tokenTimeSteps.equals(lastPartialResult.tokenTimeSteps);
    }

    private boolean hasSavedCheckpoint() {
        return lastPartialCheckpoints != null && !lastPartialCheckpoints.isEmpty();
    }

    private void updatePartialDecodeProgress(BeamSearchTransducerDecoder.DecodeResult decodeResult) {
        lastPartialFeatureCount = featureBuffer == null ? -1 : featureBuffer.size();
        lastPartialSegmentEndMs = segmentEndMs;
        lastDecodedTimeStep = decodeResult == null ? 0 : Math.max(0, decodeResult.timeSteps);
        lastPartialCheckpoints = decoder == null ? Collections.emptyList() : decoder.copyCheckpoints();
    }

    private static BeamSearchTransducerDecoder.DecodeCheckpoint selectCheckpointAtOrBefore(
            List<BeamSearchTransducerDecoder.DecodeCheckpoint> checkpoints,
            int timeStep
    ) {
        if (checkpoints == null || checkpoints.isEmpty()) {
            return null;
        }
        for (int index = checkpoints.size() - 1; index >= 0; index--) {
            BeamSearchTransducerDecoder.DecodeCheckpoint checkpoint = checkpoints.get(index);
            if (checkpoint != null && checkpoint.timeStep <= timeStep) {
                return checkpoint;
            }
        }
        return checkpoints.get(0);
    }

    public void setPerfTracker(StreamingPerfTracker perfTracker) {
        this.perfTracker = perfTracker;
    }

    public DecodeCallMetrics getLastDecodeCallMetrics() {
        return lastDecodeCallMetrics;
    }

    private DecodedTokensResult decodedTokensFrom(BeamSearchTransducerDecoder.DecodeResult decodeResult) {
        if (decodeResult == null) {
            return new DecodedTokensResult(Collections.emptyList(), "", Collections.emptyList());
        }
        return timedDecodedTokensFrom(decodeResult).decodedTokens;
    }

    public void resetSegment() {
        segmentStartMs = -1L;
        segmentEndMs = -1L;
        sampleBuffer = new ArrayList<>();
        featureBuffer = new ArrayList<>();
        lastPartialResult = null;
        lastPartialDecodedTokens = null;
        lastPartialFeatureCount = -1;
        lastPartialSegmentEndMs = -1L;
        lastDecodedTimeStep = 0;
        lastPartialCheckpoints = Collections.emptyList();
        lastDecodeCallMetrics = DecodeCallMetrics.empty();
        
        if (featureExtractor != null) {
            featureExtractor.reset();
        }
        if (decoder != null) {
            decoder.reset();
        }
    }

    private TimedDecodedTokens timedDecodedTokensFrom(BeamSearchTransducerDecoder.DecodeResult decodeResult) {
        if (decodeResult == null) {
            return new TimedDecodedTokens(
                    new DecodedTokensResult(Collections.emptyList(), "", Collections.emptyList()),
                    0L,
                    0L
            );
        }
        long tokenDecodeStartMs = SystemClock.elapsedRealtime();
        String rawText = tokenizer.decode(decodeResult.tokenIds);
        long tokenDecodeMs = SystemClock.elapsedRealtime() - tokenDecodeStartMs;

        long timestampStartMs = SystemClock.elapsedRealtime();
        List<Integer> tokenTimeSteps = config.enableTokenTimestamps ? decodeResult.tokenTimeSteps : null;
        List<TokenTimestamp> timestamps = computeTokenTimestamps(
                decodeResult.tokenIds,
                tokenTimeSteps,
                decodeResult.timeSteps,
                segmentStartMs,
                segmentEndMs
        );
        long timestampMs = SystemClock.elapsedRealtime() - timestampStartMs;
        return new TimedDecodedTokens(
                new DecodedTokensResult(decodeResult.tokenIds, rawText, timestamps),
                tokenDecodeMs,
                timestampMs
        );
    }

    private void recordPerfSample(DecodeCallMetrics metrics) {
        if (perfTracker == null || metrics == null) {
            return;
        }
        perfTracker.recordDecodeAttemptWork(
                metrics.encoderFramesThisCall,
                metrics.validEncoderStepsThisCall,
                metrics.decodeStepsThisCall,
                metrics.decoderSessionRunsThisCall,
                metrics.joinerSessionRunsThisCall
        );
        perfTracker.addFeatureMaterializeMs(metrics.featureMaterializeMs);
        perfTracker.addEncoderRunMs(metrics.encoderRunMs);
        perfTracker.addDecodeLoopMs(metrics.decodeLoopMs);
        perfTracker.addTokenDecodeMs(metrics.tokenDecodeMs);
        perfTracker.addTimestampMs(metrics.timestampMs);
    }

    static PartialDecodePlan planPartialDecode(
            boolean enablePhase2,
            int currentFeatureCount,
            int lastPartialFeatureCount,
            boolean hasPartialResult,
            boolean hasCheckpoint,
            int lastDecodedTimeStep,
            int overlapSteps
    ) {
        if (hasPartialResult && currentFeatureCount == lastPartialFeatureCount) {
            return new PartialDecodePlan(PartialDecodeAction.REUSE_CACHED, 0);
        }
        if (!hasPartialResult || currentFeatureCount < lastPartialFeatureCount) {
            return new PartialDecodePlan(PartialDecodeAction.FULL_REDECODE, 0);
        }
        if (!enablePhase2 || !hasCheckpoint) {
            return new PartialDecodePlan(PartialDecodeAction.FULL_REDECODE, 0);
        }
        int resumeStep = Math.max(0, lastDecodedTimeStep - Math.max(0, overlapSteps));
        return new PartialDecodePlan(PartialDecodeAction.RESUME_FROM_CHECKPOINT, resumeStep);
    }

    enum PartialDecodeAction {
        REUSE_CACHED,
        RESUME_FROM_CHECKPOINT,
        FULL_REDECODE
    }

    static final class PartialDecodePlan {
        final PartialDecodeAction action;
        final int resumeStep;

        PartialDecodePlan(PartialDecodeAction action, int resumeStep) {
            this.action = action == null ? PartialDecodeAction.FULL_REDECODE : action;
            this.resumeStep = Math.max(0, resumeStep);
        }
    }

    public static final class DecodeCallMetrics {
        public final long encoderFramesThisCall;
        public final long validEncoderStepsThisCall;
        public final long decodeStepsThisCall;
        public final int decoderSessionRunsThisCall;
        public final int joinerSessionRunsThisCall;
        public final long featureMaterializeMs;
        public final long encoderRunMs;
        public final long decodeLoopMs;
        public final long tokenDecodeMs;
        public final long timestampMs;
        public final long totalMs;

        DecodeCallMetrics(
                long encoderFramesThisCall,
                long validEncoderStepsThisCall,
                long decodeStepsThisCall,
                int decoderSessionRunsThisCall,
                int joinerSessionRunsThisCall,
                long featureMaterializeMs,
                long encoderRunMs,
                long decodeLoopMs,
                long tokenDecodeMs,
                long timestampMs,
                long totalMs
        ) {
            this.encoderFramesThisCall = Math.max(0L, encoderFramesThisCall);
            this.validEncoderStepsThisCall = Math.max(0L, validEncoderStepsThisCall);
            this.decodeStepsThisCall = Math.max(0L, decodeStepsThisCall);
            this.decoderSessionRunsThisCall = Math.max(0, decoderSessionRunsThisCall);
            this.joinerSessionRunsThisCall = Math.max(0, joinerSessionRunsThisCall);
            this.featureMaterializeMs = Math.max(0L, featureMaterializeMs);
            this.encoderRunMs = Math.max(0L, encoderRunMs);
            this.decodeLoopMs = Math.max(0L, decodeLoopMs);
            this.tokenDecodeMs = Math.max(0L, tokenDecodeMs);
            this.timestampMs = Math.max(0L, timestampMs);
            this.totalMs = Math.max(0L, totalMs);
        }

        public static DecodeCallMetrics empty() {
            return new DecodeCallMetrics(0L, 0L, 0L, 0, 0, 0L, 0L, 0L, 0L, 0L, 0L);
        }

        public static DecodeCallMetrics reused(long totalMs) {
            return new DecodeCallMetrics(0L, 0L, 0L, 0, 0, 0L, 0L, 0L, 0L, 0L, totalMs);
        }

        public static DecodeCallMetrics failed(long totalMs) {
            return reused(totalMs);
        }
    }

    private static final class TimedDecodedTokens {
        final DecodedTokensResult decodedTokens;
        final long tokenDecodeMs;
        final long timestampMs;

        TimedDecodedTokens(DecodedTokensResult decodedTokens, long tokenDecodeMs, long timestampMs) {
            this.decodedTokens = decodedTokens;
            this.tokenDecodeMs = Math.max(0L, tokenDecodeMs);
            this.timestampMs = Math.max(0L, timestampMs);
        }
    }
    
}
