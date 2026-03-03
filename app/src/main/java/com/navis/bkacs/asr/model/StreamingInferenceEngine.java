package com.navis.bkacs.asr.model;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.LogMelFeatureExtractor;
import com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoder;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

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
    private final String modelName;
    private final boolean modelReady;
    
    private final LogMelFeatureExtractor featureExtractor;
    private final BeamSearchTransducerDecoder decoder;
    private final BpeTokenizer tokenizer;
    
    private long segmentStartMs = -1L;
    private long segmentEndMs = -1L;
    private List<Short> sampleBuffer;
    private List<float[]> featureBuffer;
    private BeamSearchTransducerDecoder.DecodeResult lastPartialResult;
    
    public StreamingInferenceEngine(
            Context context,
            RecognizerConfig.InferenceConfig config,
            RecognizerConfig.ModelConfig modelConfig,
            boolean modelReady,
            OnnxSessionManager sessionManager) throws OrtException, IOException {
        
        this.config = config;
        this.modelName = modelConfig.modelName;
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
            long segmentStartMs,
            long segmentEndMs
    ) {
        if (tokenTimeSteps == null || tokenTimeSteps.isEmpty()) {
            return Collections.emptyList();
        }

        List<TokenTimestamp> result = new ArrayList<>();

        for (int i = 0; i < tokenTimeSteps.size(); i++) {
            int tokenId = (tokenIds != null && i < tokenIds.size()) ? tokenIds.get(i) : -1;
            String token = tokenizer.decode(Collections.singletonList(tokenId));
            result.add(new TokenTimestamp(token, segmentStartMs, segmentEndMs));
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
            String text = tokenizer.decode(lastPartialResult.tokenIds);

            List<Integer> tokenTimeSteps = config.enableTokenTimestamps ? getTokenTimeSteps(lastPartialResult) : null;
            List<TokenTimestamp> timestamps = computeTokenTimestamps(lastPartialResult.tokenIds, tokenTimeSteps, segmentStartMs, segmentEndMs);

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
            String text = tokenizer.decode(finalResult.tokenIds);

            List<Integer> tokenTimeSteps = config.enableTokenTimestamps ? getTokenTimeSteps(finalResult) : null;
            List<TokenTimestamp> timestamps = computeTokenTimestamps(finalResult.tokenIds, tokenTimeSteps, segmentStartMs, segmentEndMs);

            resetSegment();
            return new DecodeResult(text, timestamps);
            
        } catch (OrtException e) {
            return new DecodeResult("Decode error: " + e.getMessage(), Collections.emptyList());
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
    
    private List<Integer> getTokenTimeSteps(BeamSearchTransducerDecoder.DecodeResult result) {
        List<Integer> timeSteps = new ArrayList<>();
        int framesPerToken = Math.max(1, result.timeSteps / Math.max(1, result.tokenIds.size()));
        
        for (int i = 0; i < result.tokenIds.size(); i++) {
            timeSteps.add(i * framesPerToken);
        }
        
        return timeSteps;
    }
}
