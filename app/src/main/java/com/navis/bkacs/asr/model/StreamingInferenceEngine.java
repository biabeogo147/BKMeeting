package com.navis.bkacs.asr.model;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.LogMelFeatureExtractor;
import com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoder;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;
import com.navis.bkacs.postprocess.runtime.PunctuationRuntime;

import android.content.Context;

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
    
    private final RecognizerConfig.InferenceConfig config;
    private final RecognizerConfig.PostProcessConfig postProcessConfig;
    private final String modelName;
    private final boolean modelReady;
    
    private final LogMelFeatureExtractor featureExtractor;
    private final BeamSearchTransducerDecoder decoder;
    private final BpeTokenizer tokenizer;
    private volatile PunctuationRuntime punctuationRuntime;
    
    private long segmentStartMs = -1L;
    private long segmentEndMs = -1L;
    private List<Short> sampleBuffer;
    private List<float[]> featureBuffer;
    private BeamSearchTransducerDecoder.DecodeResult lastPartialResult;
    
    public StreamingInferenceEngine(
            Context context,
            RecognizerConfig.InferenceConfig config,
            RecognizerConfig.ModelConfig modelConfig,
            RecognizerConfig.PostProcessConfig postProcessConfig,
            boolean modelReady,
            OnnxSessionManager sessionManager) throws OrtException, IOException {
        
        this.config = config;
        this.modelName = modelConfig.modelName;
        this.postProcessConfig = postProcessConfig == null ? new RecognizerConfig.PostProcessConfig() : postProcessConfig;
        this.modelReady = modelReady;

        this.featureExtractor = new LogMelFeatureExtractor();
        
        if (modelReady) {
            OnnxModelInspector.ModelIoSpec ioSpec = OnnxModelInspector.inspect(
                    modelConfig.modelName,
                    sessionManager.getEncoderSession(),
                    sessionManager.getDecoderSession(),
                    sessionManager.getJoinerSession()
            );
            
            this.decoder = new BeamSearchTransducerDecoder(
                    OrtEnvironment.getEnvironment(),
                    sessionManager.getEncoderSession(),
                    sessionManager.getDecoderSession(),
                    sessionManager.getJoinerSession(),
                    ioSpec,
                    BEAM_SIZE
            );
            
            String tokensPath = modelConfig.assetsModelDir + "/tokens.txt";
            this.tokenizer = BpeTokenizer.loadFromAssets(context, tokensPath);
            this.punctuationRuntime = new PunctuationRuntime(this.postProcessConfig, this.tokenizer);
        } else {
            this.decoder = null;
            this.tokenizer = null;
            this.punctuationRuntime = null;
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
        

        int samplesPerFrame = 160;
        while (sampleBuffer.size() >= samplesPerFrame * FEATURE_CHUNK_FRAMES) {
            short[] chunk = new short[samplesPerFrame * FEATURE_CHUNK_FRAMES];
            for (int i = 0; i < chunk.length; i++) {
                chunk[i] = sampleBuffer.get(i);
            }
            sampleBuffer.subList(0, chunk.length).clear();

            float[][] features = featureExtractor.extract(chunk);
            Collections.addAll(featureBuffer, features);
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

    public DecodeResult decodePartial() {
        if (!modelReady || decoder == null) {
            return new DecodeResult("Model not ready", Collections.emptyList());
        }

        
        if (featureBuffer.isEmpty()) {
            return new DecodeResult("", Collections.emptyList());
        }
        
        try {
            float[][] features = featureBuffer.toArray(new float[0][]);
            decoder.encodeFeatures(features);
            
            while (decoder.decodeStep()) {
                // Continue decoding
            }
            
            lastPartialResult = decoder.getPartialResult();
            String text = punctuationRuntime.processTokens(lastPartialResult.tokenIds);

            List<Integer> tokenTimeSteps = config.enableTokenTimestamps ? lastPartialResult.tokenTimeSteps : null;
            List<TokenTimestamp> timestamps = computeTokenTimestamps(lastPartialResult.tokenIds, tokenTimeSteps, lastPartialResult.timeSteps, segmentStartMs, segmentEndMs);

            return new DecodeResult(text, timestamps);
            
        } catch (OrtException e) {
            return new DecodeResult("Decode error: " + e.getMessage(), Collections.emptyList());
        }
    }
    
    public DecodeResult finalizeSegment() {
        if (!modelReady || decoder == null) {
            return new DecodeResult("Model not ready", Collections.emptyList());
        }


        try {
            if (!sampleBuffer.isEmpty()) {
                short[] remaining = new short[sampleBuffer.size()];
                for (int i = 0; i < remaining.length; i++) {
                    remaining[i] = sampleBuffer.get(i);
                }
                float[][] features = featureExtractor.extract(remaining);
                Collections.addAll(featureBuffer, features);
            }
            
            float[][] allFeatures = featureBuffer.toArray(new float[0][]);
            decoder.encodeFeatures(allFeatures);
            
            while (decoder.decodeStep()) {
                // Continue decoding
            }
            
            BeamSearchTransducerDecoder.DecodeResult finalResult = decoder.finalizeDecode();
            String text = punctuationRuntime.processTokens(finalResult.tokenIds);

            List<Integer> tokenTimeSteps = config.enableTokenTimestamps ? finalResult.tokenTimeSteps : null;
            List<TokenTimestamp> timestamps = computeTokenTimestamps(finalResult.tokenIds, tokenTimeSteps, finalResult.timeSteps, segmentStartMs, segmentEndMs);

            resetSegment();
            return new DecodeResult(text, timestamps);
            
        } catch (OrtException e) {
            return new DecodeResult("Decode error: " + e.getMessage(), Collections.emptyList());
        }
    }
    

    public void updatePostProcessModel(RecognizerConfig.PostProcessConfig.ModelConfig modelConfig) {
        if (tokenizer == null) {
            return;
        }
        RecognizerConfig.PostProcessConfig.ModelConfig nextModel =
                modelConfig == null ? postProcessConfig.model : modelConfig;
        RecognizerConfig.PostProcessConfig next = new RecognizerConfig.PostProcessConfig(
                postProcessConfig.enabled,
                postProcessConfig.windowTokenCount,
                nextModel
        );
        PunctuationRuntime runtime = punctuationRuntime;
        if (runtime != null) {
            runtime.updateModel(next.model);
        }
    }

    public void resetSegment() {
        segmentStartMs = -1L;
        segmentEndMs = -1L;
        sampleBuffer = new ArrayList<>();
        featureBuffer = new ArrayList<>();
        lastPartialResult = null;
        
        if (featureExtractor != null) {
            featureExtractor.reset();
        }
        if (decoder != null) {
            decoder.reset();
        }
    }
    
}
