package com.navis.bkacs.postprocess.model;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.tokenizer.PunctuationTokenizer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PunctuationInferenceEngine {
    private static final String INPUT_IDS = "input_ids";
    private static final String ATTENTION_MASK = "attention_mask";
    private static final String DECODER_INPUT_IDS = "decoder_input_ids";
    private static final String DECODER_ATTENTION_MASK = "decoder_attention_mask";
    private static final int DEFAULT_MAX_DECODE_LENGTH = 128;

    private final PostProcessConfig config;
    private final SessionRunner sessionRunner;
    private final PunctuationTokenizer tokenizer;
    private final SessionBinding sessionBinding;
    private final int maxSourceLength;
    private final int maxDecodeLength;

    public PunctuationInferenceEngine(PostProcessConfig config,
                                      PunctuationOnnxSessionManager sessionManager) throws Exception {
        this(config, sessionManager, new FallbackTokenizer());
    }

    public PunctuationInferenceEngine(PostProcessConfig config,
                                      PunctuationOnnxSessionManager sessionManager,
                                      PunctuationTokenizer tokenizer) throws Exception {
        this(config, new OrtSessionRunner(sessionManager), tokenizer, DEFAULT_MAX_DECODE_LENGTH);
    }

    PunctuationInferenceEngine(PostProcessConfig config,
                               SessionRunner sessionRunner,
                               PunctuationTokenizer tokenizer,
                               int maxDecodeLength) throws Exception {
        this.config = config == null ? new PostProcessConfig() : config;
        this.sessionRunner = sessionRunner;
        this.tokenizer = tokenizer;
        SessionBinding binding;
        try {
            binding = SessionBinding.tryCreate(sessionRunner.getInputInfo());
        } catch (Exception e) {
            binding = null;
        }
        this.sessionBinding = binding;
        this.maxSourceLength = tokenizer.getMaxSourceLength();
        this.maxDecodeLength = Math.max(1, maxDecodeLength);
    }

    public String process(DecodedTokensResult decodedTokens) {
        String fallback = decodedTokens == null ? "" : decodedTokens.rawText;
        String normalizedText = normalizeInputText(fallback);
        if (normalizedText.isEmpty() || sessionBinding == null) {
            return fallback;
        }

        try {
            long[] inputIds = tokenizer.encode(normalizedText, maxSourceLength);
            if (inputIds.length == 0) {
                return fallback;
            }

            long[] attentionMask = ones(inputIds.length);
            List<Integer> decoderIds = new ArrayList<>();
            decoderIds.add(tokenizer.getDecoderStartTokenId());

            for (int step = 0; step < maxDecodeLength; step++) {
                long[] decoderInputIds = toLongArray(decoderIds);
                long[] decoderAttentionMask = ones(decoderInputIds.length);
                Object logits = sessionRunner.run(sessionBinding.buildInputs(
                        inputIds,
                        attentionMask,
                        decoderInputIds,
                        decoderAttentionMask
                ));
                int nextTokenId = argmaxLastLogits(logits);
                decoderIds.add(nextTokenId);
                if (nextTokenId == tokenizer.getEosTokenId()) {
                    break;
                }
            }

            if (decoderIds.size() <= 1) {
                return fallback;
            }
            List<Integer> generatedIds = decoderIds.subList(1, decoderIds.size());
            String result = tokenizer.decode(generatedIds);
            return result.isEmpty() ? fallback : result;
        } catch (Exception e) {
            return fallback;
        }
    }

    String normalizeInputText(String rawText) {
        if (rawText == null) {
            return "";
        }
        String trimmed = rawText.trim();
        if (trimmed.isEmpty()) {
            return "";
        }

        PostProcessConfig.ModelConfig modelConfig = config == null ? null : config.model;
        if (modelConfig == null || !modelConfig.isRealtime) {
            return trimmed;
        }

        int windowTokenCount = Math.max(1, config.windowTokenCount);
        String[] tokens = trimmed.split("\\s+");
        if (tokens.length <= windowTokenCount) {
            return trimmed;
        }

        StringBuilder builder = new StringBuilder();
        for (int i = tokens.length - windowTokenCount; i < tokens.length; i++) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(tokens[i]);
        }
        return builder.toString();
    }

    static int argmaxLastLogits(Object logits) {
        if (logits instanceof float[][][]) {
            float[][][] tensor = (float[][][]) logits;
            return argmax(tensor[0][tensor[0].length - 1]);
        }
        if (logits instanceof float[][]) {
            float[][] tensor = (float[][]) logits;
            return argmax(tensor[tensor.length - 1]);
        }
        if (logits instanceof long[][][]) {
            long[][][] tensor = (long[][][]) logits;
            return argmax(tensor[0][tensor[0].length - 1]);
        }
        if (logits instanceof long[][]) {
            long[][] tensor = (long[][]) logits;
            return argmax(tensor[tensor.length - 1]);
        }
        throw new IllegalArgumentException("Unsupported logits type: " + (logits == null ? "null" : logits.getClass()));
    }

    private static int argmax(float[] values) {
        int bestIndex = 0;
        float bestValue = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < values.length; i++) {
            if (values[i] > bestValue) {
                bestValue = values[i];
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private static int argmax(long[] values) {
        int bestIndex = 0;
        long bestValue = Long.MIN_VALUE;
        for (int i = 0; i < values.length; i++) {
            if (values[i] > bestValue) {
                bestValue = values[i];
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private static long[] ones(int length) {
        long[] values = new long[length];
        Arrays.fill(values, 1L);
        return values;
    }

    private static long[] toLongArray(List<Integer> ids) {
        long[] values = new long[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            values[i] = ids.get(i);
        }
        return values;
    }

    interface SessionRunner {
        Map<String, NodeInfo> getInputInfo() throws Exception;
        Object run(Map<String, long[][]> inputs) throws Exception;
    }

    private static final class OrtSessionRunner implements SessionRunner {
        private final PunctuationOnnxSessionManager sessionManager;

        private OrtSessionRunner(PunctuationOnnxSessionManager sessionManager) {
            this.sessionManager = sessionManager;
        }

        @Override
        public Map<String, NodeInfo> getInputInfo() throws Exception {
            return sessionManager.getSession().getInputInfo();
        }

        @Override
        public Object run(Map<String, long[][]> inputs) throws Exception {
            OrtSession session = sessionManager.getSession();
            List<OnnxTensor> tensors = new ArrayList<>();
            Map<String, OnnxTensor> runtimeInputs = new LinkedHashMap<>();
            try {
                for (Map.Entry<String, long[][]> entry : inputs.entrySet()) {
                    OnnxTensor tensor = OnnxTensor.createTensor(sessionManager.getEnvironment(), entry.getValue());
                    tensors.add(tensor);
                    runtimeInputs.put(entry.getKey(), tensor);
                }
                try (OrtSession.Result result = session.run(runtimeInputs)) {
                    return result.get(0).getValue();
                }
            } finally {
                for (OnnxTensor tensor : tensors) {
                    tensor.close();
                }
            }
        }
    }

    static final class SessionBinding {
        private final String inputIdsName;
        private final String attentionMaskName;
        private final String decoderInputIdsName;
        private final String decoderAttentionMaskName;

        private SessionBinding(String inputIdsName,
                               String attentionMaskName,
                               String decoderInputIdsName,
                               String decoderAttentionMaskName) {
            this.inputIdsName = inputIdsName;
            this.attentionMaskName = attentionMaskName;
            this.decoderInputIdsName = decoderInputIdsName;
            this.decoderAttentionMaskName = decoderAttentionMaskName;
        }

        static SessionBinding tryCreate(Map<String, NodeInfo> inputInfo) {
            if (inputInfo == null || inputInfo.isEmpty()) {
                return null;
            }
            if (!validateTensor(inputInfo, INPUT_IDS)
                    || !validateTensor(inputInfo, ATTENTION_MASK)
                    || !validateTensor(inputInfo, DECODER_INPUT_IDS)
                    || !validateTensor(inputInfo, DECODER_ATTENTION_MASK)) {
                return null;
            }

            return new SessionBinding(
                    INPUT_IDS,
                    ATTENTION_MASK,
                    DECODER_INPUT_IDS,
                    DECODER_ATTENTION_MASK
            );
        }

        Map<String, long[][]> buildInputs(long[] inputIds,
                                          long[] attentionMask,
                                          long[] decoderInputIds,
                                          long[] decoderAttentionMask) {
            Map<String, long[][]> inputs = new LinkedHashMap<>();
            inputs.put(inputIdsName, new long[][]{inputIds});
            inputs.put(attentionMaskName, new long[][]{attentionMask});
            inputs.put(decoderInputIdsName, new long[][]{decoderInputIds});
            inputs.put(decoderAttentionMaskName, new long[][]{decoderAttentionMask});
            return inputs;
        }

        private static boolean validateTensor(Map<String, NodeInfo> inputInfo, String name) {
            NodeInfo nodeInfo = inputInfo.get(name);
            if (nodeInfo == null) {
                return false;
            }
            return nodeInfo.getInfo() instanceof TensorInfo;
        }
    }

    static boolean supportsDirectTextInput(Map<String, NodeInfo> inputInfo) {
        return false;
    }

    String extractText(OnnxValue value) throws Exception {
        if (value == null) {
            return null;
        }
        Object raw = value.getValue();
        if (raw instanceof String) {
            return (String) raw;
        }
        if (raw instanceof String[]) {
            String[] array = (String[]) raw;
            return array.length == 0 ? null : array[0];
        }
        if (raw instanceof String[][]) {
            String[][] array = (String[][]) raw;
            return array.length == 0 || array[0].length == 0 ? null : array[0][0];
        }
        return raw == null ? null : raw.toString();
    }

    private static final class FallbackTokenizer implements PunctuationTokenizer {
        @Override
        public long[] encode(String text, int maxLength) {
            return new long[0];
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
            return 512;
        }
    }
}
