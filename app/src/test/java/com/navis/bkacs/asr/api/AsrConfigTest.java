package com.navis.bkacs.asr.api;

import org.junit.Assert;
import org.junit.Test;

import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.RuntimeConfig;

import java.lang.reflect.Field;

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
        Assert.assertTrue(config.inference.enablePhase1);
        Assert.assertTrue(config.inference.enablePhase2);
        Assert.assertTrue(config.inference.enablePhase3);
        Assert.assertTrue(config.inference.enablePhase4);
        Assert.assertTrue(readEnablePhase5(config.inference));
        Assert.assertTrue(readEnablePhase6(config.inference));
        Assert.assertEquals(1, config.inference.partialBeamSize);
        Assert.assertEquals(5, config.inference.finalBeamSize);
        Assert.assertEquals(AsrConfig.InferenceConfig.PartialDecodeMode.BEAM, config.inference.partialDecodeMode);
        Assert.assertEquals(200, config.inference.emitPartialIntervalMs);
        Assert.assertEquals(80, config.inference.maxBufferedChunks);
        Assert.assertEquals("zipformer/fp32", config.model.modelName);
        Assert.assertEquals("models/asr/zipformer/fp32", config.model.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.model.bundleManifestFileName);
        Assert.assertEquals("models/asr/zipformer/fp32", config.model.localModelSubdir);
        Assert.assertTrue(config.model.isBundleBacked());
        Assert.assertFalse(config.preprocess.enableAec);
        Assert.assertFalse(config.preprocess.enableNs);
        Assert.assertFalse(config.preprocess.enableAgc);
        Assert.assertEquals(ExecutionMode.CPU_ONLY, config.runtime.executionMode);
    }

    @Test
    public void customValues_preserved() {
        AsrConfig config = new AsrConfig(
                new AsrConfig.AudioConfig(8000, 1, 10, android.media.MediaRecorder.AudioSource.MIC),
                new AsrConfig.PreprocessConfig(true, true, true),
                new AsrConfig.PipelineConfig(false),
                new AsrConfig.VadConfig(500, 100),
                new AsrConfig.InferenceConfig(
                        false,
                        500,
                        100,
                        4,
                        2,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        2,
                        6,
                        AsrConfig.InferenceConfig.PartialDecodeMode.GREEDY
                ),
                new AsrConfig.ModelConfig(
                        "custom/model",
                        "models/asr/custom/fp32",
                        "bundle_manifest.json",
                        "models/asr/custom/fp32"
                ),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "burst", true)
        );

        Assert.assertEquals(8000, config.audio.sampleRate);
        Assert.assertFalse(config.pipeline.enableVad);
        Assert.assertEquals(500, config.vad.silenceDurationMs);
        Assert.assertFalse(config.inference.enableTokenTimestamps);
        Assert.assertFalse(config.inference.enablePhase1);
        Assert.assertFalse(config.inference.enablePhase2);
        Assert.assertFalse(config.inference.enablePhase3);
        Assert.assertFalse(config.inference.enablePhase4);
        Assert.assertFalse(readEnablePhase5(config.inference));
        Assert.assertFalse(readEnablePhase6(config.inference));
        Assert.assertEquals(2, config.inference.partialBeamSize);
        Assert.assertEquals(6, config.inference.finalBeamSize);
        Assert.assertEquals(AsrConfig.InferenceConfig.PartialDecodeMode.GREEDY, config.inference.partialDecodeMode);
        Assert.assertEquals("custom/model", config.model.modelName);
        Assert.assertEquals("models/asr/custom/fp32", config.model.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.model.bundleManifestFileName);
        Assert.assertEquals("models/asr/custom/fp32", config.model.localModelSubdir);
        Assert.assertTrue(config.model.isBundleBacked());
        Assert.assertTrue(config.preprocess.enableAec);
        Assert.assertTrue(config.preprocess.enableNs);
        Assert.assertTrue(config.preprocess.enableAgc);
        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, config.runtime.executionMode);
        Assert.assertEquals("burst", config.runtime.htpPerformanceMode);
    }

    @Test
    public void modelConfig_exposesOnlyBundleBackedShape() {
        assertNoField("assetsModelDir");
        assertNoField("encoderFileName");
        assertNoField("decoderFileName");
        assertNoField("joinerFileName");
        assertNoField("tokensFileName");
        assertNoMethod("isLegacyAssetBacked");
    }

    private static void assertNoField(String name) {
        try {
            AsrConfig.ModelConfig.class.getField(name);
            Assert.fail("Unexpected legacy ASR field remains: " + name);
        } catch (NoSuchFieldException expected) {
            // Expected: ASR is bundle-backed only.
        }
    }

    private static void assertNoMethod(String name) {
        try {
            AsrConfig.ModelConfig.class.getMethod(name);
            Assert.fail("Unexpected legacy ASR method remains: " + name);
        } catch (NoSuchMethodException expected) {
            // Expected: ASR is bundle-backed only.
        }
    }

    private static boolean readEnablePhase5(AsrConfig.InferenceConfig inferenceConfig) {
        try {
            Field field = AsrConfig.InferenceConfig.class.getField("enablePhase5");
            return field.getBoolean(inferenceConfig);
        } catch (Exception exception) {
            throw new AssertionError("enablePhase5 field should exist on InferenceConfig", exception);
        }
    }

    private static boolean readEnablePhase6(AsrConfig.InferenceConfig inferenceConfig) {
        try {
            Field field = AsrConfig.InferenceConfig.class.getField("enablePhase6");
            return field.getBoolean(inferenceConfig);
        } catch (Exception exception) {
            throw new AssertionError("enablePhase6 field should exist on InferenceConfig", exception);
        }
    }
}
