package com.navis.bkacs.asr.api;

import org.junit.Assert;
import org.junit.Test;

public class AsrConfigTest {
    @Test
    public void defaults_areExpected() {
        AsrConfig config = new AsrConfig();

        Assert.assertEquals(16000, config.audio.sampleRate);
        Assert.assertEquals(1, config.audio.channels);
        Assert.assertEquals(20, config.audio.chunkMs);
        Assert.assertTrue(config.pipeline.enableVad);
        Assert.assertEquals(300, config.vad.silenceDurationMs);
        Assert.assertEquals(50, config.vad.speechDurationMs);
        Assert.assertTrue(config.inference.enableTokenTimestamps);
        Assert.assertEquals(200, config.inference.emitPartialIntervalMs);
        Assert.assertEquals(80, config.inference.maxBufferedChunks);
        Assert.assertEquals("zipformer/fp32", config.model.modelName);
        Assert.assertEquals("models/asr/zipformer/fp32", config.model.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.model.bundleManifestFileName);
        Assert.assertEquals("models/asr/zipformer/fp32", config.model.localModelSubdir);
        Assert.assertTrue(config.model.isBundleBacked());
        Assert.assertFalse(config.model.isLegacyAssetBacked());
        Assert.assertFalse(config.preprocess.enableAec);
        Assert.assertFalse(config.preprocess.enableNs);
        Assert.assertFalse(config.preprocess.enableAgc);
    }

    @Test
    public void customValues_preserved() {
        AsrConfig config = new AsrConfig(
                new AsrConfig.AudioConfig(8000, 1, 10, android.media.MediaRecorder.AudioSource.MIC),
                new AsrConfig.PreprocessConfig(true, true, true),
                new AsrConfig.PipelineConfig(false),
                new AsrConfig.VadConfig(500, 100),
                new AsrConfig.InferenceConfig(false, 500, 100, 4, 2),
                new AsrConfig.ModelConfig("custom/model", "models/asr/custom/fp32", "enc.onnx", "dec.onnx", "join.onnx", "tok.txt", "models/asr/custom/fp32")
        );

        Assert.assertEquals(8000, config.audio.sampleRate);
        Assert.assertFalse(config.pipeline.enableVad);
        Assert.assertEquals(500, config.vad.silenceDurationMs);
        Assert.assertFalse(config.inference.enableTokenTimestamps);
        Assert.assertEquals("custom/model", config.model.modelName);
        Assert.assertEquals("models/asr/custom/fp32", config.model.assetsModelDir);
        Assert.assertEquals("models/asr/custom/fp32", config.model.localModelSubdir);
        Assert.assertFalse(config.model.isBundleBacked());
        Assert.assertTrue(config.model.isLegacyAssetBacked());
        Assert.assertTrue(config.preprocess.enableAec);
        Assert.assertTrue(config.preprocess.enableNs);
        Assert.assertTrue(config.preprocess.enableAgc);
    }
}
