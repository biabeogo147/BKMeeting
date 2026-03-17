package com.navis.bkacs.postprocess.model;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;
import org.mockito.Mockito;

import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class PunctuationInferenceEngineTest {
    @Test
    public void normalizeInputText_keepsLastWindowTokens() throws Exception {
        PunctuationInferenceEngine engine = createEngine(new PostProcessConfig(true, 3, new PostProcessConfig.ModelConfig()));

        String result = engine.normalizeInputText("mot hai ba bon nam");

        Assert.assertEquals("ba bon nam", result);
    }

    @Test
    public void supportsDirectTextInput_returnsFalseForTokenizerStyleModel() throws Exception {
        Map<String, NodeInfo> inputInfo = new LinkedHashMap<>();
        inputInfo.put("input_ids", new NodeInfo("input_ids", createTensorInfo(8)));
        inputInfo.put("attention_mask", new NodeInfo("attention_mask", createTensorInfo(8)));

        Assert.assertFalse(PunctuationInferenceEngine.supportsDirectTextInput(inputInfo));
    }

    @Test
    public void extractText_supportsStringArrays() throws Exception {
        PunctuationInferenceEngine engine = createEngine(new PostProcessConfig());
        OnnxValue value = Mockito.mock(OnnxValue.class);
        Mockito.when(value.getValue()).thenReturn(new String[]{"Xin chao."});

        String result = engine.extractText(value);

        Assert.assertEquals("Xin chao.", result);
    }

    @Test
    public void process_returnsFallbackWhenSessionRunFails() throws Exception {
        PunctuationOnnxSessionManager sessionManager = Mockito.mock(PunctuationOnnxSessionManager.class);
        OrtSession session = Mockito.mock(OrtSession.class);
        Mockito.when(sessionManager.getSession()).thenReturn(session);
        Mockito.when(session.getInputInfo()).thenReturn(singleInputInfo());
        Mockito.when(sessionManager.getEnvironment()).thenThrow(new IllegalStateException("boom"));

        PunctuationInferenceEngine engine = new PunctuationInferenceEngine(new PostProcessConfig(), sessionManager);

        String result = engine.process(new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList()));

        Assert.assertEquals("xin chao", result);
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config) throws Exception {
        PunctuationOnnxSessionManager sessionManager = Mockito.mock(PunctuationOnnxSessionManager.class);
        OrtSession session = Mockito.mock(OrtSession.class);
        Mockito.when(sessionManager.getSession()).thenReturn(session);
        Mockito.when(session.getInputInfo()).thenReturn(singleInputInfo());
        return new PunctuationInferenceEngine(config, sessionManager);
    }

    private static Map<String, NodeInfo> singleInputInfo() throws Exception {
        Map<String, NodeInfo> map = new LinkedHashMap<>();
        map.put("input", new NodeInfo("input", createTensorInfo(12)));
        return map;
    }

    private static TensorInfo createTensorInfo(int typeInt) throws Exception {
        Constructor<TensorInfo> constructor = TensorInfo.class.getDeclaredConstructor(long[].class, String[].class, int.class);
        constructor.setAccessible(true);
        return constructor.newInstance(new long[]{1}, new String[]{""}, typeInt);
    }
}
