package com.navis.bkacs.postprocess.model;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.TensorInfo;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.modelbundle.AiHubIoContract;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.tokenizer.PunctuationTokenizer;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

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

        Assert.assertEquals("mot hai ba bon nam", result);
    }

    @Test
    public void process_tailWindowPromotesOnlyTailButReturnsFullTranscript() throws Exception {
        TailAwareTokenizer tokenizer = new TailAwareTokenizer();
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(
                        true,
                        3,
                        new PostProcessConfig.ModelConfig(),
                        new com.navis.bkacs.runtime.RuntimeConfig(),
                        new PostProcessConfig.StrategyConfig(
                                PostProcessConfig.StrategyConfig.Mode.TAIL_WINDOW,
                                3,
                                48,
                                8,
                                16
                        )
                ),
                tokenizer,
                fixedShapeInputInfo(),
                AiHubIoContract.none(),
                inputs -> twoStepLogits(inputs)
        );

        String result = engine.process(new DecodedTokensResult(Collections.emptyList(), "mot hai ba bon nam", Collections.emptyList()));

        Assert.assertEquals("mot hai ba, bon nam.", result);
        Assert.assertEquals(List.of("ba bon nam"), tokenizer.encodedTexts);
    }

    @Test
    public void process_overlapChunksStitchesOutputsWithoutRepeatingOverlap() throws Exception {
        ChunkAwareTokenizer tokenizer = new ChunkAwareTokenizer();
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(
                        true,
                        24,
                        new PostProcessConfig.ModelConfig(),
                        new com.navis.bkacs.runtime.RuntimeConfig(),
                        new PostProcessConfig.StrategyConfig(
                                PostProcessConfig.StrategyConfig.Mode.OVERLAP_CHUNKS,
                                24,
                                4,
                                1,
                                16
                        )
                ),
                tokenizer,
                fixedShapeInputInfo(),
                AiHubIoContract.none(),
                inputs -> twoStepLogits(inputs)
        );

        String result = engine.process(new DecodedTokensResult(
                Collections.emptyList(),
                "mot hai ba bon nam sau bay tam chin",
                Collections.emptyList()
        ));

        Assert.assertEquals("mot hai, ba bon. nam, sau bay. tam chin.", result);
        Assert.assertEquals(
                List.of("mot hai ba bon", "bon nam sau bay", "bay tam chin"),
                tokenizer.encodedTexts
        );
    }

    @Test
    public void process_fastPromoteThenRefine_returnsRefinedFullTranscriptForSynchronousCall() throws Exception {
        FastPromoteTokenizer tokenizer = new FastPromoteTokenizer();
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(
                        true,
                        24,
                        new PostProcessConfig.ModelConfig(),
                        new com.navis.bkacs.runtime.RuntimeConfig(),
                        new PostProcessConfig.StrategyConfig(
                                PostProcessConfig.StrategyConfig.Mode.FAST_PROMOTE_THEN_REFINE,
                                24,
                                48,
                                8,
                                3
                        )
                ),
                tokenizer,
                fixedShapeInputInfo(),
                AiHubIoContract.none(),
                inputs -> twoStepLogits(inputs)
        );

        String result = engine.process(new DecodedTokensResult(
                Collections.emptyList(),
                "mot hai ba bon nam",
                Collections.emptyList()
        ));

        Assert.assertEquals("mot hai, ba bon nam.", result);
        Assert.assertEquals(List.of("mot hai ba bon nam"), tokenizer.encodedTexts);
    }

    @Test
    public void processFastPromoteCandidate_usesFastTailWindowAndRequestsRefinement() throws Exception {
        FastPromoteTokenizer tokenizer = new FastPromoteTokenizer();
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(
                        true,
                        24,
                        new PostProcessConfig.ModelConfig(),
                        new com.navis.bkacs.runtime.RuntimeConfig(),
                        new PostProcessConfig.StrategyConfig(
                                PostProcessConfig.StrategyConfig.Mode.FAST_PROMOTE_THEN_REFINE,
                                24,
                                48,
                                8,
                                3
                        )
                ),
                tokenizer,
                fixedShapeInputInfo(),
                AiHubIoContract.none(),
                inputs -> twoStepLogits(inputs)
        );

        String result = engine.processFastPromoteCandidate(new DecodedTokensResult(
                Collections.emptyList(),
                "mot hai ba bon nam",
                Collections.emptyList()
        ));

        Assert.assertEquals("mot hai ba, bon nam.", result);
        Assert.assertTrue(engine.requiresFastPromoteRefinement(new DecodedTokensResult(
                Collections.emptyList(),
                "mot hai ba bon nam",
                Collections.emptyList()
        )));
        Assert.assertEquals(List.of("ba bon nam"), tokenizer.encodedTexts);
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

    @Test
    public void process_padsFixedShapeInputsAndReadsActiveDecoderStep() throws Exception {
        Map<String, NodeInfo> fixedShapeInputInfo = new LinkedHashMap<>();
        fixedShapeInputInfo.put("input_ids", new NodeInfo("input_ids", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("attention_mask", new NodeInfo("attention_mask", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("decoder_input_ids", new NodeInfo("decoder_input_ids", createTensorInfo(new long[]{1, 3}, 8)));
        fixedShapeInputInfo.put("decoder_attention_mask", new NodeInfo("decoder_attention_mask", createTensorInfo(new long[]{1, 3}, 8)));
        RecordingTokenizer tokenizer = new RecordingTokenizer();
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(),
                tokenizer,
                fixedShapeInputInfo,
                AiHubIoContract.none(),
                inputs -> {
                    long[][] inputIds = (long[][]) inputs.get("input_ids");
                    long[][] attentionMask = (long[][]) inputs.get("attention_mask");
                    long[][] decoderInputIds = (long[][]) inputs.get("decoder_input_ids");
                    long[][] decoderAttentionMask = (long[][]) inputs.get("decoder_attention_mask");

                    Assert.assertArrayEquals(new long[]{11L, 12L, 0L, 0L}, inputIds[0]);
                    Assert.assertArrayEquals(new long[]{1L, 1L, 0L, 0L}, attentionMask[0]);

                    if (decoderInputIds[0][1] == 0L) {
                        Assert.assertArrayEquals(new long[]{9L, 0L, 0L}, decoderInputIds[0]);
                        Assert.assertArrayEquals(new long[]{1L, 0L, 0L}, decoderAttentionMask[0]);
                        return logitsWithTokenAtPosition(0, 7);
                    }

                    Assert.assertArrayEquals(new long[]{9L, 7L, 0L}, decoderInputIds[0]);
                    Assert.assertArrayEquals(new long[]{1L, 1L, 0L}, decoderAttentionMask[0]);
                    return logitsWithTokenAtPosition(1, 2);
                },
                3
        );

        String result = engine.process(new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList()));

        Assert.assertEquals("punctuated", result);
        Assert.assertEquals(List.of(7, 2), tokenizer.lastDecodedIds);
    }

    @Test
    public void process_usesInt32InputsWhenAiHubIoContractRequestsTruncate64BitIo() throws Exception {
        Map<String, NodeInfo> fixedShapeInputInfo = new LinkedHashMap<>();
        fixedShapeInputInfo.put("input_ids", new NodeInfo("input_ids", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("attention_mask", new NodeInfo("attention_mask", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("decoder_input_ids", new NodeInfo("decoder_input_ids", createTensorInfo(new long[]{1, 3}, 8)));
        fixedShapeInputInfo.put("decoder_attention_mask", new NodeInfo("decoder_attention_mask", createTensorInfo(new long[]{1, 3}, 8)));
        RecordingTokenizer tokenizer = new RecordingTokenizer();
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(),
                tokenizer,
                fixedShapeInputInfo,
                AiHubIoContract.fromJson("{"
                        + "\"inputs\":["
                        + "{\"name\":\"input_ids\",\"dtype\":\"int32\",\"source_dtype\":\"int64\"},"
                        + "{\"name\":\"attention_mask\",\"dtype\":\"int32\",\"source_dtype\":\"int64\"},"
                        + "{\"name\":\"decoder_input_ids\",\"dtype\":\"int32\",\"source_dtype\":\"int64\"},"
                        + "{\"name\":\"decoder_attention_mask\",\"dtype\":\"int32\",\"source_dtype\":\"int64\"}"
                        + "],"
                        + "\"special_handling\":[\"truncate_64bit_io required\"]"
                        + "}"),
                inputs -> {
                    Assert.assertTrue(inputs.get("input_ids") instanceof int[][]);
                    Assert.assertTrue(inputs.get("attention_mask") instanceof int[][]);
                    Assert.assertTrue(inputs.get("decoder_input_ids") instanceof int[][]);
                    Assert.assertTrue(inputs.get("decoder_attention_mask") instanceof int[][]);

                    int[][] inputIds = (int[][]) inputs.get("input_ids");
                    int[][] attentionMask = (int[][]) inputs.get("attention_mask");
                    int[][] decoderInputIds = (int[][]) inputs.get("decoder_input_ids");
                    int[][] decoderAttentionMask = (int[][]) inputs.get("decoder_attention_mask");

                    Assert.assertArrayEquals(new int[]{11, 12, 0, 0}, inputIds[0]);
                    Assert.assertArrayEquals(new int[]{1, 1, 0, 0}, attentionMask[0]);

                    if (decoderInputIds[0][1] == 0) {
                        Assert.assertArrayEquals(new int[]{9, 0, 0}, decoderInputIds[0]);
                        Assert.assertArrayEquals(new int[]{1, 0, 0}, decoderAttentionMask[0]);
                        return logitsWithTokenAtPosition(0, 7);
                    }

                    Assert.assertArrayEquals(new int[]{9, 7, 0}, decoderInputIds[0]);
                    Assert.assertArrayEquals(new int[]{1, 1, 0}, decoderAttentionMask[0]);
                    return logitsWithTokenAtPosition(1, 2);
                },
                3
        );

        String result = engine.process(new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList()));

        Assert.assertEquals("punctuated", result);
        Assert.assertEquals(List.of(7, 2), tokenizer.lastDecodedIds);
    }

    @Test
    public void process_reusesCachedOutputWhenNormalizedInputIsUnchanged() throws Exception {
        Map<String, NodeInfo> fixedShapeInputInfo = new LinkedHashMap<>();
        fixedShapeInputInfo.put("input_ids", new NodeInfo("input_ids", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("attention_mask", new NodeInfo("attention_mask", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("decoder_input_ids", new NodeInfo("decoder_input_ids", createTensorInfo(new long[]{1, 3}, 8)));
        fixedShapeInputInfo.put("decoder_attention_mask", new NodeInfo("decoder_attention_mask", createTensorInfo(new long[]{1, 3}, 8)));
        RecordingTokenizer tokenizer = new RecordingTokenizer();
        AtomicInteger sessionRunCount = new AtomicInteger();
        PunctuationInferenceEngine engine = createEngine(
                new PostProcessConfig(),
                tokenizer,
                fixedShapeInputInfo,
                AiHubIoContract.none(),
                inputs -> {
                    sessionRunCount.incrementAndGet();
                    long[][] decoderInputIds = (long[][]) inputs.get("decoder_input_ids");
                    if (decoderInputIds[0][1] == 0L) {
                        return logitsWithTokenAtPosition(0, 7);
                    }
                    return logitsWithTokenAtPosition(1, 2);
                },
                3
        );

        DecodedTokensResult decodedTokens = new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList());

        Assert.assertEquals("punctuated", engine.process(decodedTokens));
        Assert.assertEquals("punctuated", engine.process(decodedTokens));
        Assert.assertEquals(2, sessionRunCount.get());
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config) throws Exception {
        return createEngine(config, new NoopTokenizer(), singleInputInfo());
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config,
                                                           PunctuationTokenizer tokenizer,
                                                           Map<String, NodeInfo> inputInfo) throws Exception {
        return createEngine(config, tokenizer, inputInfo, AiHubIoContract.none(), inputs -> new float[][][]{{{1.0f}}});
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config,
                                                           PunctuationTokenizer tokenizer,
                                                           Map<String, NodeInfo> inputInfo,
                                                           RunDelegate runner) throws Exception {
        return createEngine(config, tokenizer, inputInfo, AiHubIoContract.none(), runner, 8);
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config,
                                                           PunctuationTokenizer tokenizer,
                                                           Map<String, NodeInfo> inputInfo,
                                                           AiHubIoContract aiHubIoContract,
                                                           RunDelegate runner) throws Exception {
        return createEngine(config, tokenizer, inputInfo, aiHubIoContract, runner, 8);
    }

    private static PunctuationInferenceEngine createEngine(PostProcessConfig config,
                                                           PunctuationTokenizer tokenizer,
                                                           Map<String, NodeInfo> inputInfo,
                                                           AiHubIoContract aiHubIoContract,
                                                           RunDelegate runner,
                                                           int maxDecodeLength) throws Exception {
        return new PunctuationInferenceEngine(
                config,
                new FixedInputInfoRunner(inputInfo, runner),
                tokenizer,
                aiHubIoContract,
                maxDecodeLength
        );
    }

    private static Map<String, NodeInfo> singleInputInfo() throws Exception {
        Map<String, NodeInfo> map = new LinkedHashMap<>();
        map.put("input", new NodeInfo("input", createTensorInfo(12)));
        return map;
    }

    private static Map<String, NodeInfo> fixedShapeInputInfo() throws Exception {
        Map<String, NodeInfo> fixedShapeInputInfo = new LinkedHashMap<>();
        fixedShapeInputInfo.put("input_ids", new NodeInfo("input_ids", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("attention_mask", new NodeInfo("attention_mask", createTensorInfo(new long[]{1, 4}, 8)));
        fixedShapeInputInfo.put("decoder_input_ids", new NodeInfo("decoder_input_ids", createTensorInfo(new long[]{1, 3}, 8)));
        fixedShapeInputInfo.put("decoder_attention_mask", new NodeInfo("decoder_attention_mask", createTensorInfo(new long[]{1, 3}, 8)));
        return fixedShapeInputInfo;
    }

    private static Object twoStepLogits(Map<String, Object> inputs) {
        long[] decoderInputIds = extractDecoderInputIds(inputs.get("decoder_input_ids"));
        if (decoderInputIds[1] == 0L) {
            return logitsWithTokenAtPosition(0, 7);
        }
        return logitsWithTokenAtPosition(1, 2);
    }

    private static long[] extractDecoderInputIds(Object tensor) {
        if (tensor instanceof long[][]) {
            return ((long[][]) tensor)[0];
        }
        if (tensor instanceof int[][]) {
            int[] ints = ((int[][]) tensor)[0];
            long[] values = new long[ints.length];
            for (int index = 0; index < ints.length; index++) {
                values[index] = ints[index];
            }
            return values;
        }
        throw new IllegalArgumentException("Unsupported tensor type: " + tensor);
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
        public Object run(Map<String, Object> inputs) throws Exception {
            return delegate.run(inputs);
        }
    }

    private interface RunDelegate {
        Object run(Map<String, Object> inputs) throws Exception;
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

    private static final class RecordingTokenizer implements PunctuationTokenizer {
        private List<Integer> lastDecodedIds = Collections.emptyList();

        @Override
        public long[] encode(String text, int maxLength) {
            return new long[]{11L, 12L};
        }

        @Override
        public String decode(List<Integer> tokenIds) {
            lastDecodedIds = List.copyOf(tokenIds);
            return tokenIds.equals(List.of(7, 2)) ? "punctuated" : "";
        }

        @Override
        public int getPadTokenId() {
            return 0;
        }

        @Override
        public int getEosTokenId() {
            return 2;
        }

        @Override
        public int getDecoderStartTokenId() {
            return 9;
        }

        @Override
        public int getMaxSourceLength() {
            return 32;
        }
    }

    private static final class TailAwareTokenizer implements PunctuationTokenizer {
        private final List<String> encodedTexts = new ArrayList<>();

        @Override
        public long[] encode(String text, int maxLength) {
            encodedTexts.add(text);
            return new long[]{11L, 12L};
        }

        @Override
        public String decode(List<Integer> tokenIds) {
            return "ba, bon nam.";
        }

        @Override
        public int getPadTokenId() {
            return 0;
        }

        @Override
        public int getEosTokenId() {
            return 2;
        }

        @Override
        public int getDecoderStartTokenId() {
            return 9;
        }

        @Override
        public int getMaxSourceLength() {
            return 32;
        }
    }

    private static final class ChunkAwareTokenizer implements PunctuationTokenizer {
        private final List<String> encodedTexts = new ArrayList<>();
        private String lastEncodedText = "";

        @Override
        public long[] encode(String text, int maxLength) {
            encodedTexts.add(text);
            lastEncodedText = text;
            return new long[]{11L, 12L};
        }

        @Override
        public String decode(List<Integer> tokenIds) {
            if ("mot hai ba bon".equals(lastEncodedText)) {
                return "mot hai, ba bon.";
            }
            if ("bon nam sau bay".equals(lastEncodedText)) {
                return "bon nam, sau bay.";
            }
            if ("bay tam chin".equals(lastEncodedText)) {
                return "bay tam chin.";
            }
            return "";
        }

        @Override
        public int getPadTokenId() {
            return 0;
        }

        @Override
        public int getEosTokenId() {
            return 2;
        }

        @Override
        public int getDecoderStartTokenId() {
            return 9;
        }

        @Override
        public int getMaxSourceLength() {
            return 32;
        }
    }

    private static final class FastPromoteTokenizer implements PunctuationTokenizer {
        private final List<String> encodedTexts = new ArrayList<>();
        private String lastEncodedText = "";

        @Override
        public long[] encode(String text, int maxLength) {
            encodedTexts.add(text);
            lastEncodedText = text;
            return new long[]{11L, 12L};
        }

        @Override
        public String decode(List<Integer> tokenIds) {
            if ("ba bon nam".equals(lastEncodedText)) {
                return "ba, bon nam.";
            }
            if ("mot hai ba bon nam".equals(lastEncodedText)) {
                return "mot hai, ba bon nam.";
            }
            return "";
        }

        @Override
        public int getPadTokenId() {
            return 0;
        }

        @Override
        public int getEosTokenId() {
            return 2;
        }

        @Override
        public int getDecoderStartTokenId() {
            return 9;
        }

        @Override
        public int getMaxSourceLength() {
            return 32;
        }
    }

    private static float[][][] logitsWithTokenAtPosition(int position, int tokenId) {
        float[][][] logits = new float[1][3][16];
        logits[0][position][tokenId] = 10.0f;
        logits[0][2][15] = 1.0f;
        return logits;
    }

    private static TensorInfo createTensorInfo(int typeInt) throws Exception {
        return createTensorInfo(new long[]{1}, typeInt);
    }

    private static TensorInfo createTensorInfo(long[] shape, int typeInt) throws Exception {
        Constructor<TensorInfo> constructor = TensorInfo.class.getDeclaredConstructor(long[].class, String[].class, int.class);
        constructor.setAccessible(true);
        return constructor.newInstance(shape, new String[]{""}, typeInt);
    }
}
