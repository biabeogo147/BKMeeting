package com.navis.bkacs.postprocess.model;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.TensorInfo;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.tokenizer.PunctuationTokenizer;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PunctuationInferenceEngineTest {
    @Test
    public void normalizeInputText_keepsLastWindowTokens() throws Exception {
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(
                        true,
                        3,
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "models/punctuation/vpcd/vpcd_balanced",
                                "bundle_manifest.json",
                                "models/punctuation/vpcd/vpcd_balanced",
                                true
                        ))
        );

        String result = engine.normalizeInputText("mot hai ba bon nam");

        Assert.assertEquals("ba bon nam", result);
    }

    @Test
    public void process_returnsFallbackWhenSessionBindingMissing() throws Exception {
        PunctuationInferenceEngine engine = createEngine(new PostProcessConfig(), new NoopTokenizer(), singleInputInfo());

        String result = engine.process(new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList()));

        Assert.assertEquals("xin chao", result);
    }

    @Test
    public void process_returnsFallbackWhenSessionRunFails() throws Exception {
        Map<String, NodeInfo> validInputInfo = new LinkedHashMap<>();
        validInputInfo.put("input_ids", new NodeInfo("input_ids", createTensorInfo(8)));
        validInputInfo.put("attention_mask", new NodeInfo("attention_mask", createTensorInfo(8)));
        validInputInfo.put("decoder_input_ids", new NodeInfo("decoder_input_ids", createTensorInfo(8)));
        validInputInfo.put("decoder_attention_mask", new NodeInfo("decoder_attention_mask", createTensorInfo(8)));
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(),
                new NoopTokenizer(),
                validInputInfo,
                inputs -> {
                    throw new IllegalStateException("boom");
                }
        );

        String result = engine.process(new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList()));

        Assert.assertEquals("xin chao", result);
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config) throws Exception {
        return createEngine(config, new NoopTokenizer(), singleInputInfo());
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config,
                                                           PunctuationTokenizer tokenizer,
                                                           Map<String, NodeInfo> inputInfo) throws Exception {
        return createEngine(config, tokenizer, inputInfo, inputs -> new float[][][]{{{1.0f}}});
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config,
                                                           PunctuationTokenizer tokenizer,
                                                           Map<String, NodeInfo> inputInfo,
                                                           RunDelegate runner) throws Exception {
        return new PunctuationInferenceEngine(
                config,
                new FixedInputInfoRunner(inputInfo, runner),
                tokenizer,
                8
        );
    }

    private static Map<String, NodeInfo> singleInputInfo() throws Exception {
        Map<String, NodeInfo> map = new LinkedHashMap<>();
        map.put("input", new NodeInfo("input", createTensorInfo(12)));
        return map;
    }

    private static final class FixedInputInfoRunner implements PunctuationInferenceEngine.SessionRunner {
        private final Map<String, NodeInfo> inputInfo;
        private final RunDelegate delegate;

        private FixedInputInfoRunner(Map<String, NodeInfo> inputInfo,
                                     RunDelegate delegate) {
            this.inputInfo = inputInfo;
            this.delegate = delegate;
        }

        @Override
        public Map<String, NodeInfo> getInputInfo() {
            return inputInfo;
        }

        @Override
        public Object run(Map<String, long[][]> inputs) throws Exception {
            return delegate.run(inputs);
        }
    }

    private interface RunDelegate {
        Object run(Map<String, long[][]> inputs) throws Exception;
    }

    private static final class NoopTokenizer implements PunctuationTokenizer {
        @Override
        public long[] encode(String text, int maxLength) {
            return new long[]{1L, 2L};
        }

        @Override
        public String decode(List<Integer> tokenIds) {
            return "";
        }

        @Override
        public int getPadTokenId() {
            return 1;
        }

        @Override
        public int getEosTokenId() {
            return 2;
        }

        @Override
        public int getDecoderStartTokenId() {
            return 2;
        }

        @Override
        public int getMaxSourceLength() {
            return 32;
        }
    }

    private static TensorInfo createTensorInfo(int typeInt) throws Exception {
        Constructor<TensorInfo> constructor = TensorInfo.class.getDeclaredConstructor(long[].class, String[].class, int.class);
        constructor.setAccessible(true);
        return constructor.newInstance(new long[]{1}, new String[]{""}, typeInt);
    }
}
