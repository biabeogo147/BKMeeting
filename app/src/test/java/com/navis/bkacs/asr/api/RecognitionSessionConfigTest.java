package com.navis.bkacs.asr.api;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;

public class RecognitionSessionConfigTest {
    @Test
    public void fromLegacyConfig_preservesAsrAndPostProcessValues() {
        RecognizerConfig legacy = new RecognizerConfig(
                new RecognizerConfig.AudioConfig(8000, 1, 10, android.media.MediaRecorder.AudioSource.MIC),
                new RecognizerConfig.PreprocessConfig(true, false, true),
                new RecognizerConfig.PipelineConfig(false),
                new RecognizerConfig.VadConfig(700, 120),
                new RecognizerConfig.InferenceConfig(false, 300, 90, 4, 2),
                new RecognizerConfig.ModelConfig("test/asr", "test", "enc.onnx", "dec.onnx", "join.onnx", "tokens.txt", "models/test"),
                new RecognizerConfig.PostProcessConfig(
                        false,
                        12,
                        new RecognizerConfig.PostProcessConfig.ModelConfig("test/punc", "assets://test")
                )
        );

        RecognitionSessionConfig session = RecognitionSessionConfig.fromLegacyConfig(legacy);

        Assert.assertEquals(8000, session.asr.audio.sampleRate);
        Assert.assertFalse(session.asr.pipeline.enableVad);
        Assert.assertEquals("test/asr", session.asr.model.modelName);
        Assert.assertFalse(session.postProcess.enabled);
        Assert.assertEquals(12, session.postProcess.windowTokenCount);
        Assert.assertEquals("test/punc", session.postProcess.model.modelName);
    }

    @Test
    public void toLegacyConfig_roundTripsPostProcessModelPath() {
        RecognitionSessionConfig session = new RecognitionSessionConfig(
                new AsrConfig(),
                new PostProcessConfig(true, 24, new PostProcessConfig.ModelConfig("punc/model", "assets://punc"))
        );

        RecognizerConfig legacy = session.toLegacyConfig();

        Assert.assertEquals("punc/model", legacy.postProcess.model.modelName);
        Assert.assertEquals("assets://punc", legacy.postProcess.model.localPath);
    }
}
