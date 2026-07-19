package com.navis.bkacs.asr.model;

import android.os.SystemClock;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.LogMelFeatureExtractor;
import com.navis.bkacs.asr.audio.ShortRingBuffer;
import com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoder;
import com.navis.bkacs.asr.decoder.ZipformerEncoderInputPreparer;
import com.navis.bkacs.asr.perf.StreamingPerfTracker;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;
import com.navis.bkacs.modelartifact.AiHubIoContract;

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
    private static final int FEATURE_CHUNK_SAMPLES = FEATURE_CHUNK_FRAMES * SAMPLES_PER_FEATURE_FRAME;
    private static final int PARTIAL_RESUME_OVERLAP_STEPS = 16;
    
    private final AsrConfig.InferenceConfig config;
    private final boolean modelReady;
    
    private final LogMelFeatureExtractor featureExtractor;
    private final BeamSearchTransducerDecoder decoder;
    private final BpeTokenizer tokenizer;
    private final Object bufferLock = new Object();
    
    private long segmentStartMs = -1L;
    private long segmentEndMs = -1L;
    private ShortRingBuffer sampleBuffer;
    private List<float[]> featureBuffer;
    private int liveSegmentSequence;
    private BeamSearchTransducerDecoder.DecodeResult lastPartialResult;
    private DecodedTokensResult lastPartialDecodedTokens;
    private int lastPartialFeatureCount;
    private long lastPartialSegmentEndMs;
    private int lastPartialSegmentSequence = -1;
    private int lastDecodedTimeStep;
    private boolean segmentHasMeaningfulPartial;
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
                    modelPaths.descriptor.artifactId,
                    sessionManager.getEncoderSession(),
                    sessionManager.getDecoderSession(),
                    sessionManager.getJoinerSession()
            );
            int fixedEncoderFrames = ZipformerEncoderInputPreparer.resolveFixedEncoderFrames(
                    modelPaths == null ? null : modelPaths.artifactManifest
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
                    config.useEncoderOutputLength
            );

            if (modelPaths == null || modelPaths.tokensPath == null || modelPaths.tokensPath.trim().isEmpty()) {
                throw new IOException(
                        "Resolved tokens path is missing for artifact: "
                                + modelPaths.descriptor.artifactId
                );
            }
            this.tokenizer = BpeTokenizer.loadFromFile(modelPaths.tokensPath);
        } else {
            this.decoder = null;
            this.tokenizer = null;
        }
        
        resetSegment();
    }
    
    public void acceptAudioChunk(AudioFrame frame) {
        synchronized (bufferLock) {
            if (segmentStartMs < 0) {
                segmentStartMs = frame.captureTimeMs;
            }
            segmentEndMs = frame.captureTimeMs;

            double audioChunkCopyMs = 0.0d;
            long copyStartedAtNs = System.nanoTime();
            sampleBuffer.append(frame.samples);
            audioChunkCopyMs += nanosToMs(System.nanoTime() - copyStartedAtNs);

            while (sampleBuffer.size() >= FEATURE_CHUNK_SAMPLES) {
                short[] chunk = new short[FEATURE_CHUNK_SAMPLES];
                copyStartedAtNs = System.nanoTime();
                sampleBuffer.drainTo(chunk, 0, chunk.length);
                audioChunkCopyMs += nanosToMs(System.nanoTime() - copyStartedAtNs);

                appendExtractedFeatures(chunk);
            }
            if (perfTracker != null && audioChunkCopyMs > 0.0d) {
                perfTracker.addAudioChunkCopyMs(audioChunkCopyMs);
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
        PreparedPartialDecode prepared = preparePartialDecodeSnapshot(1);
        return decodePreparedPartial(prepared);
    }

    public PreparedPartialDecode preparePartialDecodeSnapshot(int minNewFeatureFrames) {
        synchronized (bufferLock) {
            if (!modelReady || featureBuffer == null) {
                return null;
            }
            SegmentSnapshot snapshot = capturePartialPreviewSnapshotLocked();
            if (snapshot.isEmpty()) {
                return null;
            }
            int requiredFrames = Math.max(1, minNewFeatureFrames);
            if (lastPartialFeatureCount < 0 || lastPartialSegmentSequence != liveSegmentSequence) {
                if (snapshot.featureCount < requiredFrames) {
                    return null;
                }
            } else if ((snapshot.featureCount - lastPartialFeatureCount) < requiredFrames) {
                return null;
            }
            return new PreparedPartialDecode(snapshot);
        }
    }

    public DecodedTokensResult decodePreparedPartial(PreparedPartialDecode prepared) {
        return decodePreparedPartial(prepared, false);
    }

    public DecodedTokensResult decodePreparedPartialWithStrongerPolicy(PreparedPartialDecode prepared) {
        return decodePreparedPartial(prepared, true);
    }

    private DecodedTokensResult decodePreparedPartial(PreparedPartialDecode prepared, boolean forceStrongerRetry) {
        long totalStartMs = SystemClock.elapsedRealtime();
        if (!modelReady || decoder == null) {
            lastDecodeCallMetrics = DecodeCallMetrics.empty();
            return DecodedTokensResult.failure("MODEL_NOT_READY", "Model not ready");
        }

        SegmentSnapshot snapshot = prepared == null ? SegmentSnapshot.empty(liveSegmentSequence) : prepared.snapshot;
        if (snapshot.isEmpty()) {
            lastDecodeCallMetrics = DecodeCallMetrics.empty();
            return DecodedTokensResult.empty();
        }

        if (!forceStrongerRetry && canReuseLastPartialResult(snapshot)) {
            if (perfTracker != null) {
                perfTracker.recordPartialReuseHit();
            }
            lastDecodeCallMetrics = DecodeCallMetrics.reused(SystemClock.elapsedRealtime() - totalStartMs);
            return lastPartialDecodedTokens == null
                    ? decodedTokensFrom(lastPartialResult, snapshot)
                    : lastPartialDecodedTokens;
        }

        try {
            long featureMaterializeStartMs = SystemClock.elapsedRealtime();
            float[][] features = snapshot.features;
            long featureMaterializeMs = SystemClock.elapsedRealtime() - featureMaterializeStartMs;

            long encoderRunStartMs = SystemClock.elapsedRealtime();
            decoder.encodeFeatures(features);
            long encoderRunMs = SystemClock.elapsedRealtime() - encoderRunStartMs;
            boolean preferHighQualityInitialPartial = config.enablePartialDecodePolicy && !segmentHasMeaningfulPartial;
            boolean useStrongerPolicy = forceStrongerRetry || preferHighQualityInitialPartial;
            AsrConfig.InferenceConfig.PartialDecodeMode activePartialDecodeMode = useStrongerPolicy
                    ? AsrConfig.InferenceConfig.PartialDecodeMode.BEAM
                    : (config.enablePartialDecodePolicy ? config.partialDecodeMode : AsrConfig.InferenceConfig.PartialDecodeMode.BEAM);
            int activePartialBeamSize = useStrongerPolicy
                    ? (config.enablePartialDecodePolicy ? config.finalBeamSize : BEAM_SIZE)
                    : (config.enablePartialDecodePolicy ? config.partialBeamSize : BEAM_SIZE);
            decoder.setDecodePolicy(
                    activePartialDecodeMode,
                    activePartialBeamSize,
                    config.enablePartialDecodePolicy && !useStrongerPolicy
            );

            PartialDecodePlan plan = planPartialDecode(
                    config.enableIncrementalPartialDecode,
                    snapshot.featureCount,
                    lastFeatureCountForSegment(snapshot.segmentSequence),
                    hasPartialResultForSegment(snapshot.segmentSequence),
                    hasSavedCheckpointForSegment(snapshot.segmentSequence),
                    lastDecodedTimeStepForSegment(snapshot.segmentSequence),
                    PARTIAL_RESUME_OVERLAP_STEPS,
                    forceStrongerRetry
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
            int encoderFramesThisCall = counters == null ? 0 : counters.encoderInputFrames;
            int validEncoderStepsThisCall = counters == null ? 0 : counters.validEncoderSteps;
            int decodeStepsThisCall = counters == null ? 0 : counters.decodeSteps;
            int decoderSessionRunsThisCall = counters == null ? 0 : counters.decoderSessionRuns;
            int joinerSessionRunsThisCall = counters == null ? 0 : counters.joinerSessionRuns;
            TimedDecodedTokens timedDecoded = timedDecodedTokensFrom(
                    partialResult,
                    snapshot.segmentStartMs,
                    snapshot.segmentEndMs
            );
            long tokenDecodeMs = timedDecoded.tokenDecodeMs;
            long timestampMs = timedDecoded.timestampMs;
            boolean retriedWithStrongerPolicy = false;
            if (!forceStrongerRetry && shouldRetryEmptyPartialWithStrongerPolicy(
                    timedDecoded.decodedTokens.rawText.trim().isEmpty(),
                    segmentHasMeaningfulPartial,
                    config.enablePartialDecodePolicy,
                    preferHighQualityInitialPartial,
                    config.partialBeamSize,
                    config.finalBeamSize
            )) {
                long retryEncoderRunStartMs = SystemClock.elapsedRealtime();
                decoder.encodeFeatures(features);
                encoderRunMs += SystemClock.elapsedRealtime() - retryEncoderRunStartMs;
                decoder.setDecodePolicy(
                        AsrConfig.InferenceConfig.PartialDecodeMode.BEAM,
                        config.finalBeamSize,
                        false
                );

                long retryDecodeLoopStartMs = SystemClock.elapsedRealtime();
                while (decoder.decodeStep()) {
                    // Continue decoding
                }
                decodeLoopMs += SystemClock.elapsedRealtime() - retryDecodeLoopStartMs;

                partialResult = decoder.getPartialResult();
                BeamSearchTransducerDecoder.DecodePerfCounters retryCounters = decoder.getLastPerfCounters();
                if (retryCounters != null) {
                    encoderFramesThisCall += retryCounters.encoderInputFrames;
                    validEncoderStepsThisCall += retryCounters.validEncoderSteps;
                    decodeStepsThisCall += retryCounters.decodeSteps;
                    decoderSessionRunsThisCall += retryCounters.decoderSessionRuns;
                    joinerSessionRunsThisCall += retryCounters.joinerSessionRuns;
                }
                timedDecoded = timedDecodedTokensFrom(
                        partialResult,
                        snapshot.segmentStartMs,
                        snapshot.segmentEndMs
                );
                tokenDecodeMs += timedDecoded.tokenDecodeMs;
                timestampMs += timedDecoded.timestampMs;
                retriedWithStrongerPolicy = true;
            }
            boolean duplicatePartial = matchesPreviousPartial(snapshot.segmentSequence, partialResult);
            updatePartialDecodeProgress(snapshot, partialResult);
            if (retriedWithStrongerPolicy && perfTracker != null) {
                perfTracker.recordPartialFullDecodeFallback();
            } else if (usedResumePath && perfTracker != null) {
                perfTracker.recordPartialResume(Math.max(0, validEncoderStepsThisCall - decodeStepsThisCall));
            } else if (!countedFallback
                    && plan.action == PartialDecodeAction.RESUME_FROM_CHECKPOINT
                    && perfTracker != null) {
                perfTracker.recordPartialFullDecodeFallback();
            }
            if (duplicatePartial) {
                lastPartialResult = partialResult;
                lastDecodeCallMetrics = new DecodeCallMetrics(
                        encoderFramesThisCall,
                        validEncoderStepsThisCall,
                        decodeStepsThisCall,
                        decoderSessionRunsThisCall,
                        joinerSessionRunsThisCall,
                        featureMaterializeMs,
                        encoderRunMs,
                        decodeLoopMs,
                        tokenDecodeMs,
                        timestampMs,
                        SystemClock.elapsedRealtime() - totalStartMs
                );
                recordPerfSample(lastDecodeCallMetrics);
                return lastPartialDecodedTokens == null
                        ? decodedTokensFrom(partialResult, snapshot)
                        : lastPartialDecodedTokens;
            }

            lastPartialResult = partialResult;
            lastPartialDecodedTokens = timedDecoded.decodedTokens;
            segmentHasMeaningfulPartial = !timedDecoded.decodedTokens.rawText.trim().isEmpty();
            lastDecodeCallMetrics = new DecodeCallMetrics(
                    encoderFramesThisCall,
                    validEncoderStepsThisCall,
                    decodeStepsThisCall,
                    decoderSessionRunsThisCall,
                    joinerSessionRunsThisCall,
                    featureMaterializeMs,
                    encoderRunMs,
                    decodeLoopMs,
                    tokenDecodeMs,
                    timestampMs,
                    SystemClock.elapsedRealtime() - totalStartMs
            );
            recordPerfSample(lastDecodeCallMetrics);
            return lastPartialDecodedTokens;

        } catch (OrtException | IllegalArgumentException e) {
            lastDecodeCallMetrics = DecodeCallMetrics.failed(SystemClock.elapsedRealtime() - totalStartMs);
            return DecodedTokensResult.failure("DECODE_ERROR", e.getMessage());
        }
    }
    
    public DecodedTokensResult finalizeSegment() {
        long totalStartMs = SystemClock.elapsedRealtime();
        if (!modelReady || decoder == null) {
            lastDecodeCallMetrics = DecodeCallMetrics.empty();
            return DecodedTokensResult.failure("MODEL_NOT_READY", "Model not ready");
        }

        SegmentSnapshot snapshot = captureFinalSnapshotAndResetLiveSegment();
        if (snapshot.isEmpty()) {
            lastDecodeCallMetrics = DecodeCallMetrics.empty();
            clearDecodeState(false);
            return DecodedTokensResult.empty();
        }

        try {
            if (canReuseLastPartialResult(snapshot)) {
                DecodedTokensResult cachedResult = lastPartialDecodedTokens == null
                        ? decodedTokensFrom(lastPartialResult, snapshot)
                        : lastPartialDecodedTokens;
                lastDecodeCallMetrics = DecodeCallMetrics.reused(SystemClock.elapsedRealtime() - totalStartMs);
                clearDecodeState(true);
                return cachedResult;
            }

            long featureMaterializeStartMs = SystemClock.elapsedRealtime();
            float[][] allFeatures = snapshot.features;
            long featureMaterializeMs = SystemClock.elapsedRealtime() - featureMaterializeStartMs;

            long encoderRunStartMs = SystemClock.elapsedRealtime();
            decoder.encodeFeatures(allFeatures);
            long encoderRunMs = SystemClock.elapsedRealtime() - encoderRunStartMs;
            decoder.setDecodePolicy(
                    AsrConfig.InferenceConfig.PartialDecodeMode.BEAM,
                    config.enablePartialDecodePolicy ? config.finalBeamSize : BEAM_SIZE,
                    false
            );

            long decodeLoopStartMs = SystemClock.elapsedRealtime();
            while (decoder.decodeStep()) {
                // Continue decoding
            }
            long decodeLoopMs = SystemClock.elapsedRealtime() - decodeLoopStartMs;

            BeamSearchTransducerDecoder.DecodeResult finalResult = decoder.finalizeDecode();
            BeamSearchTransducerDecoder.DecodePerfCounters counters = decoder.getLastPerfCounters();
            TimedDecodedTokens timedDecoded = timedDecodedTokensFrom(finalResult, snapshot.segmentStartMs, snapshot.segmentEndMs);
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

            clearDecodeState(true);
            return decoded;

        } catch (OrtException | IllegalArgumentException e) {
            lastDecodeCallMetrics = DecodeCallMetrics.failed(SystemClock.elapsedRealtime() - totalStartMs);
            clearDecodeState(true);
            return DecodedTokensResult.failure("DECODE_ERROR", e.getMessage());
        }
    }

    public boolean hasPartialWork(int minNewFeatureFrames) {
        synchronized (bufferLock) {
            if (!modelReady || featureBuffer == null || featureBuffer.isEmpty()) {
                return false;
            }
            int requiredFrames = Math.max(1, minNewFeatureFrames);
            if (lastPartialFeatureCount < 0 || lastPartialSegmentSequence != liveSegmentSequence) {
                return featureBuffer.size() >= requiredFrames;
            }
            return (featureBuffer.size() - lastPartialFeatureCount) >= requiredFrames;
        }
    }

    private boolean canReuseLastPartialResult(SegmentSnapshot snapshot) {
        return lastPartialResult != null
                && snapshot != null
                && shouldReusePartialResult(
                snapshot.segmentSequence,
                lastPartialSegmentSequence,
                snapshot.featureCount,
                lastPartialFeatureCount,
                snapshot.segmentEndMs,
                lastPartialSegmentEndMs
        );
    }

    private boolean matchesPreviousPartial(int segmentSequence, BeamSearchTransducerDecoder.DecodeResult decodeResult) {
        return decodeResult != null
                && lastPartialResult != null
                && segmentSequence == lastPartialSegmentSequence
                && decodeResult.timeSteps == lastPartialResult.timeSteps
                && decodeResult.tokenIds.equals(lastPartialResult.tokenIds)
                && decodeResult.tokenTimeSteps.equals(lastPartialResult.tokenTimeSteps);
    }

    private boolean hasSavedCheckpointForSegment(int segmentSequence) {
        return segmentSequence == lastPartialSegmentSequence
                && lastPartialCheckpoints != null
                && !lastPartialCheckpoints.isEmpty();
    }

    private void updatePartialDecodeProgress(SegmentSnapshot snapshot, BeamSearchTransducerDecoder.DecodeResult decodeResult) {
        if (snapshot == null) {
            return;
        }
        synchronized (bufferLock) {
            lastPartialFeatureCount = snapshot.featureCount;
            lastPartialSegmentEndMs = snapshot.segmentEndMs;
            lastPartialSegmentSequence = snapshot.segmentSequence;
        }
        lastDecodedTimeStep = decodeResult == null ? 0 : Math.max(0, decodeResult.timeSteps);
        lastPartialCheckpoints = decoder == null ? Collections.emptyList() : decoder.copyCheckpoints();
    }

    private int lastFeatureCountForSegment(int segmentSequence) {
        return segmentSequence == lastPartialSegmentSequence ? lastPartialFeatureCount : -1;
    }

    private int lastDecodedTimeStepForSegment(int segmentSequence) {
        return segmentSequence == lastPartialSegmentSequence ? lastDecodedTimeStep : 0;
    }

    private boolean hasPartialResultForSegment(int segmentSequence) {
        return segmentSequence == lastPartialSegmentSequence && lastPartialResult != null;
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

    private DecodedTokensResult decodedTokensFrom(
            BeamSearchTransducerDecoder.DecodeResult decodeResult,
            SegmentSnapshot snapshot
    ) {
        if (decodeResult == null) {
            return DecodedTokensResult.empty();
        }
        long startMs = snapshot == null ? -1L : snapshot.segmentStartMs;
        long endMs = snapshot == null ? -1L : snapshot.segmentEndMs;
        return timedDecodedTokensFrom(decodeResult, startMs, endMs).decodedTokens;
    }

    public void resetSegment() {
        synchronized (bufferLock) {
            resetLiveSegmentLocked(false);
        }
        clearDecodeState(true);
        lastDecodeCallMetrics = DecodeCallMetrics.empty();
    }

    private TimedDecodedTokens timedDecodedTokensFrom(
            BeamSearchTransducerDecoder.DecodeResult decodeResult,
            long decodeSegmentStartMs,
            long decodeSegmentEndMs
    ) {
        if (decodeResult == null) {
            return new TimedDecodedTokens(
                    DecodedTokensResult.empty(),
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
                decodeSegmentStartMs,
                decodeSegmentEndMs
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

    private void appendExtractedFeatures(short[] samples) {
        long extractStartedAtNs = System.nanoTime();
        float[][] features = featureExtractor.extract(samples);
        double featureExtractMs = nanosToMs(System.nanoTime() - extractStartedAtNs);
        Collections.addAll(featureBuffer, features);
        if (perfTracker != null) {
            perfTracker.recordFeatureFramesSeen(features.length);
            perfTracker.recordFeatureExtract(featureExtractMs, features.length);
        }
    }

    private float[][] previewResidualFeaturesLocked() {
        if (featureExtractor == null || sampleBuffer == null || sampleBuffer.isEmpty()) {
            return new float[0][];
        }
        short[] residualSamples = sampleBuffer.toArray();
        if (residualSamples.length == 0) {
            return new float[0][];
        }
        return featureExtractor.previewExtract(residualSamples);
    }

    private SegmentSnapshot capturePartialPreviewSnapshotLocked() {
        if (featureBuffer == null) {
            return SegmentSnapshot.empty(liveSegmentSequence);
        }
        float[][] previewFeatures = previewResidualFeaturesLocked();
        int snapshotFeatureCount = featureBuffer.size() + previewFeatures.length;
        if (snapshotFeatureCount <= 0) {
            return SegmentSnapshot.empty(liveSegmentSequence);
        }
        float[][] snapshotFeatures = new float[snapshotFeatureCount][];
        int cursor = 0;
        for (float[] featureFrame : featureBuffer) {
            snapshotFeatures[cursor++] = featureFrame;
        }
        for (float[] previewFeatureFrame : previewFeatures) {
            snapshotFeatures[cursor++] = previewFeatureFrame;
        }
        return new SegmentSnapshot(
                snapshotFeatures,
                snapshotFeatureCount,
                segmentStartMs,
                segmentEndMs,
                liveSegmentSequence
        );
    }

    private SegmentSnapshot captureFinalSnapshotAndResetLiveSegment() {
        synchronized (bufferLock) {
            if ((featureBuffer == null || featureBuffer.isEmpty())
                    && (sampleBuffer == null || sampleBuffer.isEmpty())) {
                return SegmentSnapshot.empty(liveSegmentSequence);
            }

            if (sampleBuffer != null && !sampleBuffer.isEmpty()) {
                long copyStartedAtNs = System.nanoTime();
                short[] remaining = sampleBuffer.drainAll();
                if (perfTracker != null) {
                    perfTracker.addAudioChunkCopyMs(nanosToMs(System.nanoTime() - copyStartedAtNs));
                }
                appendExtractedFeatures(remaining);
            }

            SegmentSnapshot snapshot = new SegmentSnapshot(
                    featureBuffer.toArray(new float[0][]),
                    featureBuffer.size(),
                    segmentStartMs,
                    segmentEndMs,
                    liveSegmentSequence
            );
            resetLiveSegmentLocked(true);
            return snapshot;
        }
    }

    private static double nanosToMs(long durationNs) {
        return Math.max(0L, durationNs) / 1_000_000.0d;
    }

    private void clearDecodeState(boolean resetDecoder) {
        lastPartialResult = null;
        lastPartialDecodedTokens = null;
        segmentHasMeaningfulPartial = false;
        synchronized (bufferLock) {
            lastPartialFeatureCount = -1;
            lastPartialSegmentEndMs = -1L;
            lastPartialSegmentSequence = -1;
        }
        lastDecodedTimeStep = 0;
        lastPartialCheckpoints = Collections.emptyList();
        if (resetDecoder && decoder != null) {
            decoder.reset();
        }
    }

    private void resetLiveSegmentLocked(boolean advanceSequence) {
        segmentStartMs = -1L;
        segmentEndMs = -1L;
        sampleBuffer = new ShortRingBuffer(FEATURE_CHUNK_SAMPLES * 2);
        featureBuffer = new ArrayList<>();
        if (featureExtractor != null) {
            featureExtractor.reset();
        }
        if (advanceSequence) {
            liveSegmentSequence++;
        }
    }

    static PartialDecodePlan planPartialDecode(
            boolean enableIncrementalPartialDecode,
            int currentFeatureCount,
            int lastPartialFeatureCount,
            boolean hasPartialResult,
            boolean hasCheckpoint,
            int lastDecodedTimeStep,
            int overlapSteps,
            boolean forceFullRedecode
    ) {
        if (forceFullRedecode) {
            return new PartialDecodePlan(PartialDecodeAction.FULL_REDECODE, 0);
        }
        if (hasPartialResult && currentFeatureCount == lastPartialFeatureCount) {
            return new PartialDecodePlan(PartialDecodeAction.REUSE_CACHED, 0);
        }
        if (!hasPartialResult || currentFeatureCount < lastPartialFeatureCount) {
            return new PartialDecodePlan(PartialDecodeAction.FULL_REDECODE, 0);
        }
        if (!enableIncrementalPartialDecode || !hasCheckpoint) {
            return new PartialDecodePlan(PartialDecodeAction.FULL_REDECODE, 0);
        }
        int resumeStep = Math.max(0, lastDecodedTimeStep - Math.max(0, overlapSteps));
        return new PartialDecodePlan(PartialDecodeAction.RESUME_FROM_CHECKPOINT, resumeStep);
    }

    static boolean shouldReusePartialResult(
            int snapshotSegmentSequence,
            int lastPartialSegmentSequence,
            int snapshotFeatureCount,
            int lastPartialFeatureCount,
            long snapshotSegmentEndMs,
            long lastPartialSegmentEndMs
    ) {
        return snapshotSegmentSequence == lastPartialSegmentSequence
                && snapshotFeatureCount == lastPartialFeatureCount
                && snapshotSegmentEndMs >= 0L
                && lastPartialSegmentEndMs >= 0L
                && (snapshotSegmentEndMs - lastPartialSegmentEndMs) <= 600L;
    }

    static boolean shouldRetryEmptyPartialWithStrongerPolicy(
            boolean partialIsEmpty,
            boolean hasMeaningfulPartialHistory,
            boolean enablePartialDecodePolicy,
            boolean forcedHighQualityInitialPass,
            int partialBeamSize,
            int finalBeamSize
    ) {
        return partialIsEmpty
                && !hasMeaningfulPartialHistory
                && enablePartialDecodePolicy
                && (forcedHighQualityInitialPass || finalBeamSize > partialBeamSize);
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

    private static final class SegmentSnapshot {
        final float[][] features;
        final int featureCount;
        final long segmentStartMs;
        final long segmentEndMs;
        final int segmentSequence;

        SegmentSnapshot(
                float[][] features,
                int featureCount,
                long segmentStartMs,
                long segmentEndMs,
                int segmentSequence
        ) {
            this.features = features == null ? new float[0][] : features;
            this.featureCount = Math.max(0, featureCount);
            this.segmentStartMs = segmentStartMs;
            this.segmentEndMs = segmentEndMs;
            this.segmentSequence = Math.max(0, segmentSequence);
        }

        static SegmentSnapshot empty(int segmentSequence) {
            return new SegmentSnapshot(new float[0][], 0, -1L, -1L, segmentSequence);
        }

        boolean isEmpty() {
            return featureCount <= 0 || features.length == 0;
        }
    }

    public static final class PreparedPartialDecode {
        private final SegmentSnapshot snapshot;

        PreparedPartialDecode(SegmentSnapshot snapshot) {
            this.snapshot = snapshot == null ? SegmentSnapshot.empty(0) : snapshot;
        }
    }
    
}
