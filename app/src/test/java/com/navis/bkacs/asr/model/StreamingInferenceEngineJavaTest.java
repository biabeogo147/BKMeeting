package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.audio.AudioFrame;

import org.junit.Assert;
import org.junit.Test;

public class StreamingInferenceEngineJavaTest {
    @Test
    public void partialContainsWordLevelTimestamps() {
        RecognizerConfig.InferenceConfig inferenceConfig = new RecognizerConfig.InferenceConfig(true, 200, 80, 2, 1);
        StreamingInferenceEngine engine = new StreamingInferenceEngine(inferenceConfig, "zipformer/fp32", true);

        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1000L));
        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1020L));
        DecodeResult partial = engine.decodePartial();

        Assert.assertFalse(partial.text.isEmpty());
        Assert.assertFalse(partial.words.isEmpty());
        for (int i = 0; i < partial.words.size(); i++) {
            Assert.assertTrue(partial.words.get(i).getEndMs() >= partial.words.get(i).getStartMs());
        }
    }
}
