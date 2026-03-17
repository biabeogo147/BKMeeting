package com.navis.bkacs.asr.api;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;

public class RecognitionSessionConfigTest {
    @Test
    public void constructor_usesProvidedAsrAndPostProcessConfigs() {
        AsrConfig asrConfig = new AsrConfig(
                new AsrConfig.AudioConfig(8000, 1, 10, android.media.MediaRecorder.AudioSource.MIC),
                new AsrConfig.PreprocessConfig(true, false, true),
                new AsrConfig.PipelineConfig(false),
                new AsrConfig.VadConfig(700, 120),
                new AsrConfig.InferenceConfig(false, 300, 90, 4, 2),
                new AsrConfig.ModelConfig("test/asr", "test", "enc.onnx", "dec.onnx", "join.onnx", "tokens.txt", "models/test")
        );
        PostProcessConfig postProcessConfig = new PostProcessConfig(
                false,
                12,
                new PostProcessConfig.ModelConfig(
                        "test/punc",
                        "punctuation/test",
                        "model.onnx",
                        "tokenizer.json",
                        "config.json",
                        "models/punctuation/test"
                )
        );

        RecognitionSessionConfig session = new RecognitionSessionConfig(asrConfig, postProcessConfig);

        Assert.assertEquals(8000, session.asr.audio.sampleRate);
        Assert.assertFalse(session.asr.pipeline.enableVad);
        Assert.assertEquals("test/asr", session.asr.model.modelName);
        Assert.assertFalse(session.postProcess.enabled);
        Assert.assertEquals(12, session.postProcess.windowTokenCount);
        Assert.assertEquals("test/punc", session.postProcess.model.modelName);
    }

    @Test
    public void constructor_fallsBackToDefaultsWhenNull() {
        RecognitionSessionConfig session = new RecognitionSessionConfig(null, null);

        Assert.assertEquals("zipformer/fp32", session.asr.model.modelName);
        Assert.assertTrue(session.postProcess.enabled);
        Assert.assertEquals(24, session.postProcess.windowTokenCount);
    }
}
