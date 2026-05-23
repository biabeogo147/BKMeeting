package com.navis.bkacs.asr.api;

import android.content.Context;
import android.content.res.AssetManager;

import com.navis.bkacs.runtime.ExecutionMode;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
public class AsrConfigLoaderTest {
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
        Assert.assertTrue(config.asr.inference.enablePhase1);
        Assert.assertTrue(config.asr.inference.enablePhase2);
        Assert.assertTrue(config.asr.inference.enablePhase3);
        Assert.assertTrue(config.asr.inference.enablePhase4);
        Assert.assertEquals(1, config.asr.inference.partialBeamSize);
        Assert.assertEquals(5, config.asr.inference.finalBeamSize);
        Assert.assertEquals(AsrConfig.InferenceConfig.PartialDecodeMode.BEAM, config.asr.inference.partialDecodeMode);
        Assert.assertEquals("htp", config.asr.runtime.qnnBackendType);
        Assert.assertEquals("burst", config.asr.runtime.htpPerformanceMode);
        Assert.assertTrue(config.asr.runtime.enableProfiling);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, config.postProcess.runtime.executionMode);
        Assert.assertEquals("balanced", config.postProcess.runtime.htpPerformanceMode);
        Assert.assertFalse(config.postProcess.runtime.enableProfiling);
    }

    @Test
    public void loadFromAssets_parsesInferenceEnablePhase1Toggle() throws Exception {
        String json = "{"
                + "\"inference\":{"
                + "\"enablePhase1\":false,"
                + "\"enablePhase2\":false,"
                + "\"enablePhase3\":false,"
                + "\"enablePhase4\":false,"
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

        Assert.assertFalse(config.asr.inference.enablePhase1);
        Assert.assertFalse(config.asr.inference.enablePhase2);
        Assert.assertFalse(config.asr.inference.enablePhase3);
        Assert.assertFalse(config.asr.inference.enablePhase4);
        Assert.assertEquals(2, config.asr.inference.partialBeamSize);
        Assert.assertEquals(6, config.asr.inference.finalBeamSize);
        Assert.assertEquals(AsrConfig.InferenceConfig.PartialDecodeMode.GREEDY, config.asr.inference.partialDecodeMode);
    }
}
