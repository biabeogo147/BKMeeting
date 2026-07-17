package com.navis.bkacs.asr.api;

import android.content.Context;
import android.content.res.AssetManager;

import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
public class AsrConfigLoaderTest {
    @Test
    public void recognitionSessionConfig_defaultsUiLiveControlsToTrue() {
        RecognitionSessionConfig config = new RecognitionSessionConfig();

        Assert.assertTrue(readLiveControlsEnabled(config));
    }

    @Test
    public void loadFromAssets_parsesAsrAndPostProcessRuntimeConfig() throws Exception {
        String json = "{"
                + "\"runtime\":{"
                + "\"executionMode\":\"AUTO_QNN_HTP_THEN_CPU\","
                + "\"qnnBackendType\":\"htp\","
                + "\"htpPerformanceMode\":\"burst\","
                + "\"enableProfiling\":true"
                + "},"
                + "\"postProcess\":{"
                + "\"strategy\":{"
                + "\"mode\":\"OVERLAP_CHUNKS\","
                + "\"tailWindowTokenCount\":20,"
                + "\"chunkTokenCount\":40,"
                + "\"chunkOverlapTokenCount\":6,"
                + "\"fastPromoteTailTokenCount\":12"
                + "},"
                + "\"runtime\":{"
                + "\"executionMode\":\"QNN_HTP_STRICT\","
                + "\"qnnBackendType\":\"htp\","
                + "\"htpPerformanceMode\":\"balanced\","
                + "\"enableProfiling\":false"
                + "}"
                + "}"
                + "}";
        Context context = Mockito.mock(Context.class);
        AssetManager assets = Mockito.mock(AssetManager.class);
        Mockito.when(context.getAssets()).thenReturn(assets);
        Mockito.when(assets.open("asr_config.json")).thenReturn(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))
        );

        RecognitionSessionConfig config = AsrConfigLoader.loadFromAssets(
                context,
                "asr_config.json",
                new RecognitionSessionConfig()
        );

        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, config.asr.runtime.executionMode);
        Assert.assertFalse(config.asr.inference.useEncoderOutputLength);
        Assert.assertTrue(config.asr.inference.enableIncrementalPartialDecode);
        Assert.assertTrue(config.asr.inference.enablePartialDecodePolicy);
        Assert.assertFalse(config.asr.inference.enablePartialDecodeCoalescing);
        Assert.assertTrue(config.asr.inference.enableAsynchronousFinalPunctuation);
        Assert.assertEquals(1, config.asr.inference.partialBeamSize);
        Assert.assertEquals(5, config.asr.inference.finalBeamSize);
        Assert.assertEquals(AsrConfig.InferenceConfig.PartialDecodeMode.BEAM, config.asr.inference.partialDecodeMode);
        Assert.assertEquals("htp", config.asr.runtime.qnnBackendType);
        Assert.assertEquals("burst", config.asr.runtime.htpPerformanceMode);
        Assert.assertTrue(config.asr.runtime.enableProfiling);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, config.postProcess.runtime.executionMode);
        Assert.assertEquals("balanced", config.postProcess.runtime.htpPerformanceMode);
        Assert.assertFalse(config.postProcess.runtime.enableProfiling);
        Assert.assertEquals(PostProcessConfig.StrategyConfig.Mode.OVERLAP_CHUNKS, config.postProcess.strategy.mode);
        Assert.assertEquals(20, config.postProcess.strategy.tailWindowTokenCount);
        Assert.assertEquals(40, config.postProcess.strategy.chunkTokenCount);
        Assert.assertEquals(6, config.postProcess.strategy.chunkOverlapTokenCount);
        Assert.assertEquals(12, config.postProcess.strategy.fastPromoteTailTokenCount);
    }

    @Test
    public void loadFromAssets_parsesBehavioralInferenceToggles() throws Exception {
        String json = "{"
                + "\"inference\":{"
                + "\"useEncoderOutputLength\":true,"
                + "\"enableIncrementalPartialDecode\":false,"
                + "\"enablePartialDecodePolicy\":false,"
                + "\"enablePartialDecodeCoalescing\":true,"
                + "\"enableAsynchronousFinalPunctuation\":false,"
                + "\"partialBeamSize\":2,"
                + "\"finalBeamSize\":6,"
                + "\"partialDecodeMode\":\"GREEDY\""
                + "}"
                + "}";
        Context context = Mockito.mock(Context.class);
        AssetManager assets = Mockito.mock(AssetManager.class);
        Mockito.when(context.getAssets()).thenReturn(assets);
        Mockito.when(assets.open("asr_config.json")).thenReturn(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))
        );

        RecognitionSessionConfig config = AsrConfigLoader.loadFromAssets(
                context,
                "asr_config.json",
                new RecognitionSessionConfig()
        );

        Assert.assertTrue(config.asr.inference.useEncoderOutputLength);
        Assert.assertFalse(config.asr.inference.enableIncrementalPartialDecode);
        Assert.assertFalse(config.asr.inference.enablePartialDecodePolicy);
        Assert.assertTrue(config.asr.inference.enablePartialDecodeCoalescing);
        Assert.assertFalse(config.asr.inference.enableAsynchronousFinalPunctuation);
        Assert.assertEquals(2, config.asr.inference.partialBeamSize);
        Assert.assertEquals(6, config.asr.inference.finalBeamSize);
        Assert.assertEquals(AsrConfig.InferenceConfig.PartialDecodeMode.GREEDY, config.asr.inference.partialDecodeMode);
    }

    @Test
    public void loadFromAssets_usesFallbackForMissingBehavioralToggles() throws Exception {
        String json = "{"
                + "\"inference\":{"
                + "\"enableTokenTimestamps\":false"
                + "}"
                + "}";
        Context context = Mockito.mock(Context.class);
        AssetManager assets = Mockito.mock(AssetManager.class);
        Mockito.when(context.getAssets()).thenReturn(assets);
        Mockito.when(assets.open("asr_config.json")).thenReturn(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))
        );

        RecognitionSessionConfig config = AsrConfigLoader.loadFromAssets(
                context,
                "asr_config.json",
                new RecognitionSessionConfig()
        );

        Assert.assertFalse(config.asr.inference.useEncoderOutputLength);
        Assert.assertTrue(config.asr.inference.enableIncrementalPartialDecode);
        Assert.assertTrue(config.asr.inference.enablePartialDecodePolicy);
        Assert.assertFalse(config.asr.inference.enablePartialDecodeCoalescing);
        Assert.assertTrue(config.asr.inference.enableAsynchronousFinalPunctuation);
    }

    @Test
    public void loadFromAssets_parsesUiLiveControlsToggle() throws Exception {
        String json = "{"
                + "\"ui\":{"
                + "\"liveControlsEnabled\":false"
                + "}"
                + "}";
        Context context = Mockito.mock(Context.class);
        AssetManager assets = Mockito.mock(AssetManager.class);
        Mockito.when(context.getAssets()).thenReturn(assets);
        Mockito.when(assets.open("asr_config.json")).thenReturn(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))
        );

        RecognitionSessionConfig config = AsrConfigLoader.loadFromAssets(
                context,
                "asr_config.json",
                recognitionSessionConfigWithUiEnabled(true)
        );

        Assert.assertFalse(readLiveControlsEnabled(config));
    }

    private static boolean readLiveControlsEnabled(RecognitionSessionConfig config) {
        try {
            Field uiField = RecognitionSessionConfig.class.getField("ui");
            Object uiConfig = uiField.get(config);
            Field liveControlsField = uiConfig.getClass().getField("liveControlsEnabled");
            return liveControlsField.getBoolean(uiConfig);
        } catch (Exception exception) {
            throw new AssertionError("ui.liveControlsEnabled should exist on RecognitionSessionConfig", exception);
        }
    }

    private static RecognitionSessionConfig recognitionSessionConfigWithUiEnabled(boolean enabled) {
        try {
            Class<?> uiClass = Class.forName("com.navis.bkacs.asr.api.RecognitionSessionConfig$UiConfig");
            Constructor<?> uiConstructor = uiClass.getConstructor(boolean.class);
            Object uiConfig = uiConstructor.newInstance(enabled);
            Constructor<RecognitionSessionConfig> sessionConstructor =
                    RecognitionSessionConfig.class.getConstructor(AsrConfig.class, PostProcessConfig.class, uiClass);
            return sessionConstructor.newInstance(new AsrConfig(), new PostProcessConfig(), uiConfig);
        } catch (Exception exception) {
            throw new AssertionError("RecognitionSessionConfig should support UiConfig construction", exception);
        }
    }
}
