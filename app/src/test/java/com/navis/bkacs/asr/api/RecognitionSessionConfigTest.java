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
                new AsrConfig.ModelConfig("zipformer")
        );
        PostProcessConfig postProcessConfig = new PostProcessConfig(
                false,
                12,
                new PostProcessConfig.ModelConfig("vpcd", false)
        );

        RecognitionSessionConfig session = new RecognitionSessionConfig(asrConfig, postProcessConfig);

        Assert.assertEquals(8000, session.asr.audio.sampleRate);
        Assert.assertFalse(session.asr.pipeline.enableVad);
        Assert.assertEquals("zipformer", session.asr.model.modelFamily);
        Assert.assertFalse(session.postProcess.enabled);
        Assert.assertEquals(12, session.postProcess.windowTokenCount);
        Assert.assertEquals("vpcd", session.postProcess.model.modelFamily);
    }

    @Test
    public void constructor_fallsBackToDefaultsWhenNull() {
        RecognitionSessionConfig session = new RecognitionSessionConfig(null, null);

        Assert.assertEquals("zipformer", session.asr.model.modelFamily);
        Assert.assertEquals("vpcd", session.postProcess.model.modelFamily);
        Assert.assertTrue(session.postProcess.enabled);
        Assert.assertEquals(24, session.postProcess.windowTokenCount);
    }
}
