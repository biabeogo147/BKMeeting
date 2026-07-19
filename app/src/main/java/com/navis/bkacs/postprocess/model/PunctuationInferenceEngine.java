package com.navis.bkacs.postprocess.model;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.modelartifact.AiHubIoContract;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.tokenizer.PunctuationTokenizer;

import java.util.ArrayList;
import java.util.Arrays;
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
    private final AiHubIoContract aiHubIoContract;
    private final int maxSourceLength;
    private final int maxDecodeLength;
    private String lastCacheKey = "";
    private String lastOutput = "";

    public PunctuationInferenceEngine(PostProcessConfig config,
                                      PunctuationOnnxSessionManager sessionManager,
                                      PunctuationTokenizer tokenizer) throws Exception {
        this(
                config,
                new OrtSessionRunner(sessionManager),
                tokenizer,
                sessionManager == null ? AiHubIoContract.none() : sessionManager.getIoContract(),
                DEFAULT_MAX_DECODE_LENGTH
        );
    }

    PunctuationInferenceEngine(PostProcessConfig config,
                               SessionRunner sessionRunner,
                               PunctuationTokenizer tokenizer,
                               AiHubIoContract aiHubIoContract,
                               int maxDecodeLength) throws Exception {
        this.config = config == null ? new PostProcessConfig() : config;
        this.sessionRunner = sessionRunner;
        this.tokenizer = tokenizer;
        this.aiHubIoContract = aiHubIoContract == null ? AiHubIoContract.none() : aiHubIoContract;
        SessionBinding binding;
        try {
            binding = SessionBinding.tryCreate(sessionRunner.getInputInfo(), this.aiHubIoContract);
        } catch (Exception e) {
            binding = null;
        }
        this.sessionBinding = binding;
        this.maxSourceLength = tokenizer.getMaxSourceLength();
        this.maxDecodeLength = Math.max(1, maxDecodeLength);
    }

    public synchronized String process(DecodedTokensResult decodedTokens) {
        return process(decodedTokens, null);
    }

    public synchronized String process(DecodedTokensResult decodedTokens, PostProcessConfig.StrategyConfig strategyOverride) {
        String fallback = decodedTokens == null ? "" : decodedTokens.rawText;
        String normalizedFullText = normalizeWhitespace(fallback);
        if (normalizedFullText.isEmpty() || sessionBinding == null) {
            return fallback;
        }

        PostProcessConfig.StrategyConfig strategyConfig = resolveStrategyConfig(strategyOverride);
        String cacheKey = buildCacheKey(normalizedFullText, strategyConfig);

        if (cacheKey.equals(lastCacheKey)) {
            return lastOutput.isEmpty() ? fallback : lastOutput;
        }

        try {
            String finalOutput = processWithResolvedStrategy(normalizedFullText, strategyConfig, fallback);
            lastCacheKey = cacheKey;
            lastOutput = finalOutput;
            return finalOutput;
        } catch (Exception e) {
            lastCacheKey = cacheKey;
            lastOutput = fallback;
            return fallback;
        }
    }

    public synchronized String processFastPromoteCandidate(DecodedTokensResult decodedTokens) {
        String fallback = decodedTokens == null ? "" : decodedTokens.rawText;
        String normalizedFullText = normalizeWhitespace(fallback);
        if (normalizedFullText.isEmpty() || sessionBinding == null) {
            return fallback;
        }

        PostProcessConfig.StrategyConfig strategyConfig = resolveStrategyConfig(null);
        if (strategyConfig.mode != PostProcessConfig.StrategyConfig.Mode.FAST_PROMOTE_THEN_REFINE) {
            return process(decodedTokens, strategyConfig);
        }

        try {
            PunctuationTextSegmentation.TailWindowPlan plan =
                    PunctuationTextSegmentation.tailWindow(
                            normalizedFullText,
                            strategyConfig.fastPromoteTailTokenCount
                    );
            String punctuatedWindow = runSinglePass(plan.windowText, plan.windowText);
            return punctuatedWindow.isEmpty() ? fallback : plan.mergePromotedWindow(punctuatedWindow);
        } catch (Exception e) {
            return fallback;
        }
    }

    public synchronized boolean requiresFastPromoteRefinement(DecodedTokensResult decodedTokens) {
        String rawText = decodedTokens == null ? "" : decodedTokens.rawText;
        PostProcessConfig.StrategyConfig strategyConfig = resolveStrategyConfig(null);
        if (strategyConfig.mode != PostProcessConfig.StrategyConfig.Mode.FAST_PROMOTE_THEN_REFINE) {
            return false;
        }
        return !PunctuationTextSegmentation
                .tailWindow(normalizeWhitespace(rawText), strategyConfig.fastPromoteTailTokenCount)
                .prefixText
                .isEmpty();
    }

    String normalizeInputText(String rawText) {
        String normalized = normalizeWhitespace(rawText);
        if (normalized.isEmpty()) {
            return "";
        }
        PostProcessConfig.StrategyConfig strategyConfig = resolveStrategyConfig(null);
        switch (strategyConfig.mode) {
            case TAIL_WINDOW:
                return PunctuationTextSegmentation.tailWindow(normalized, strategyConfig.tailWindowTokenCount).windowText;
            case FAST_PROMOTE_THEN_REFINE:
                return normalized;
            case FULL_TRANSCRIPT:
            case OVERLAP_CHUNKS:
            default:
                return normalized;
        }
    }

    private String processWithResolvedStrategy(
            String normalizedFullText,
            PostProcessConfig.StrategyConfig strategyConfig,
            String fallback
    ) throws Exception {
        switch (strategyConfig.mode) {
            case TAIL_WINDOW: {
                PunctuationTextSegmentation.TailWindowPlan plan =
                        PunctuationTextSegmentation.tailWindow(normalizedFullText, strategyConfig.tailWindowTokenCount);
                String punctuatedWindow = runSinglePass(plan.windowText, plan.windowText);
                return punctuatedWindow.isEmpty() ? fallback : plan.mergePromotedWindow(punctuatedWindow);
            }
            case OVERLAP_CHUNKS: {
                List<PunctuationTextSegmentation.ChunkPlan> chunks =
                        PunctuationTextSegmentation.overlapChunks(
                                normalizedFullText,
                                strategyConfig.chunkTokenCount,
                                strategyConfig.chunkOverlapTokenCount
                        );
                List<PunctuationTextSegmentation.ChunkResult> results = new ArrayList<>(chunks.size());
                for (PunctuationTextSegmentation.ChunkPlan chunk : chunks) {
                    String punctuatedChunk = runSinglePass(chunk.windowText, chunk.windowText);
                    results.add(new PunctuationTextSegmentation.ChunkResult(
                            chunk.windowText,
                            punctuatedChunk.isEmpty() ? chunk.windowText : punctuatedChunk,
                            chunk.overlapTokenCount
                    ));
                }
                String merged = PunctuationTextSegmentation.stitchChunkOutputs(results);
                return merged.isEmpty() ? fallback : merged;
            }
            case FAST_PROMOTE_THEN_REFINE: {
                return runSinglePass(normalizedFullText, fallback);
            }
            case FULL_TRANSCRIPT:
            default: {
                String punctuated = runSinglePass(normalizedFullText, fallback);
                return punctuated.isEmpty() ? fallback : punctuated;
            }
        }
    }

    private PostProcessConfig.StrategyConfig resolveStrategyConfig(PostProcessConfig.StrategyConfig strategyOverride) {
        if (strategyOverride != null) {
            return strategyOverride;
        }
        return config == null || config.strategy == null
                ? PostProcessConfig.StrategyConfig.defaultsForWindow(
                        config == null ? 24 : config.windowTokenCount
                )
                : config.strategy;
    }

    private String runSinglePass(String normalizedText, String fallbackText) throws Exception {
        if (normalizedText == null || normalizedText.isEmpty()) {
            return fallbackText == null ? "" : fallbackText;
        }

        long[] inputIds = tokenizer.encode(normalizedText, maxSourceLength);
        if (inputIds.length == 0) {
            return fallbackText == null ? "" : fallbackText;
        }

        long[] attentionMask = ones(inputIds.length);
        List<Integer> decoderIds = new ArrayList<>();
        decoderIds.add(tokenizer.getDecoderStartTokenId());

        for (int step = 0; step < maxDecodeLength; step++) {
            long[] decoderInputIds = toLongArray(decoderIds);
            long[] decoderAttentionMask = ones(decoderInputIds.length);
            PreparedInputs preparedInputs = sessionBinding.buildInputs(
                    inputIds,
                    attentionMask,
                    decoderInputIds,
                    decoderAttentionMask,
                    tokenizer.getPadTokenId()
            );
            Object logits = sessionRunner.run(preparedInputs.inputs);
            int nextTokenId = argmaxLogitsAtPosition(logits, preparedInputs.activeDecoderIndex);
            decoderIds.add(nextTokenId);
            if (nextTokenId == tokenizer.getEosTokenId()) {
                break;
            }
        }

        if (decoderIds.size() <= 1) {
            return fallbackText == null ? "" : fallbackText;
        }
        List<Integer> generatedIds = decoderIds.subList(1, decoderIds.size());
        String result = tokenizer.decode(generatedIds);
        return result.isEmpty() ? (fallbackText == null ? "" : fallbackText) : result;
    }

    private static String normalizeWhitespace(String rawText) {
        if (rawText == null) {
            return "";
        }
        return rawText.trim().replaceAll("\\s+", " ");
    }

    private static String buildCacheKey(String normalizedFullText, PostProcessConfig.StrategyConfig strategyConfig) {
        return strategyConfig.mode.name()
                + "|tail=" + strategyConfig.tailWindowTokenCount
                + "|chunk=" + strategyConfig.chunkTokenCount
                + "|overlap=" + strategyConfig.chunkOverlapTokenCount
                + "|fast=" + strategyConfig.fastPromoteTailTokenCount
                + "|text=" + normalizedFullText;
    }

    static int argmaxLogitsAtPosition(Object logits, int position) {
        if (logits instanceof float[][][]) {
            float[][][] tensor = (float[][][]) logits;
            return argmax(tensor[0][resolvePosition(position, tensor[0].length)]);
        }
        if (logits instanceof float[][]) {
            float[][] tensor = (float[][]) logits;
            return argmax(tensor[resolvePosition(position, tensor.length)]);
        }
        if (logits instanceof long[][][]) {
            long[][][] tensor = (long[][][]) logits;
            return argmax(tensor[0][resolvePosition(position, tensor[0].length)]);
        }
        if (logits instanceof long[][]) {
            long[][] tensor = (long[][]) logits;
            return argmax(tensor[resolvePosition(position, tensor.length)]);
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

    private static int resolvePosition(int requestedPosition, int length) {
        if (length <= 0) {
            throw new IllegalArgumentException("Logits tensor must contain at least one decode position");
        }
        if (requestedPosition < 0) {
            return 0;
        }
        if (requestedPosition >= length) {
            return length - 1;
        }
        return requestedPosition;
    }

    interface SessionRunner {
        Map<String, NodeInfo> getInputInfo() throws Exception;
        Object run(Map<String, Object> inputs) throws Exception;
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
        public Object run(Map<String, Object> inputs) throws Exception {
            OrtSession session = sessionManager.getSession();
            List<OnnxTensor> tensors = new ArrayList<>();
            Map<String, OnnxTensor> runtimeInputs = new LinkedHashMap<>();
            try {
                for (Map.Entry<String, Object> entry : inputs.entrySet()) {
                    OnnxTensor tensor = createTensor(sessionManager.getEnvironment(), entry.getValue());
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

        private static OnnxTensor createTensor(ai.onnxruntime.OrtEnvironment environment, Object value) throws Exception {
            if (value instanceof int[][]) {
                return OnnxTensor.createTensor(environment, (int[][]) value);
            }
            if (value instanceof long[][]) {
                return OnnxTensor.createTensor(environment, (long[][]) value);
            }
            throw new IllegalArgumentException("Unsupported punctuation tensor input type: " + (value == null ? "null" : value.getClass()));
        }
    }

    static final class SessionBinding {
        private final String inputIdsName;
        private final String attentionMaskName;
        private final String decoderInputIdsName;
        private final String decoderAttentionMaskName;
        private final int fixedInputIdsLength;
        private final int fixedDecoderInputIdsLength;
        private final AiHubIoContract aiHubIoContract;

        private SessionBinding(String inputIdsName,
                               String attentionMaskName,
                               String decoderInputIdsName,
                               String decoderAttentionMaskName,
                               int fixedInputIdsLength,
                               int fixedDecoderInputIdsLength,
                               AiHubIoContract aiHubIoContract) {
            this.inputIdsName = inputIdsName;
            this.attentionMaskName = attentionMaskName;
            this.decoderInputIdsName = decoderInputIdsName;
            this.decoderAttentionMaskName = decoderAttentionMaskName;
            this.fixedInputIdsLength = fixedInputIdsLength;
            this.fixedDecoderInputIdsLength = fixedDecoderInputIdsLength;
            this.aiHubIoContract = aiHubIoContract == null ? AiHubIoContract.none() : aiHubIoContract;
        }

        static SessionBinding tryCreate(Map<String, NodeInfo> inputInfo, AiHubIoContract aiHubIoContract) {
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
                    DECODER_ATTENTION_MASK,
                    resolveFixedSequenceLength(inputInfo.get(INPUT_IDS)),
                    resolveFixedSequenceLength(inputInfo.get(DECODER_INPUT_IDS)),
                    aiHubIoContract
            );
        }

        PreparedInputs buildInputs(long[] inputIds,
                                   long[] attentionMask,
                                   long[] decoderInputIds,
                                   long[] decoderAttentionMask,
                                   int padTokenId) {
            long[] preparedInputIds = padToFixedLength(inputIds, fixedInputIdsLength, padTokenId);
            long[] preparedAttentionMask = padToFixedLength(attentionMask, fixedInputIdsLength, 0L);
            long[] preparedDecoderInputIds = padToFixedLength(decoderInputIds, fixedDecoderInputIdsLength, padTokenId);
            long[] preparedDecoderAttentionMask = padToFixedLength(
                    decoderAttentionMask,
                    fixedDecoderInputIdsLength,
                    0L
            );
            Map<String, Object> inputs = new LinkedHashMap<>();
            inputs.put(inputIdsName, wrapBatchTensor(inputIdsName, preparedInputIds));
            inputs.put(attentionMaskName, wrapBatchTensor(attentionMaskName, preparedAttentionMask));
            inputs.put(decoderInputIdsName, wrapBatchTensor(decoderInputIdsName, preparedDecoderInputIds));
            inputs.put(decoderAttentionMaskName, wrapBatchTensor(decoderAttentionMaskName, preparedDecoderAttentionMask));
            return new PreparedInputs(inputs, Math.max(0, decoderInputIds.length - 1));
        }

        private Object wrapBatchTensor(String inputName, long[] values) {
            if (aiHubIoContract.requiresInt32Input(inputName)) {
                int[] narrowed = new int[values.length];
                for (int index = 0; index < values.length; index++) {
                    narrowed[index] = Math.toIntExact(values[index]);
                }
                return new int[][]{narrowed};
            }
            return new long[][]{values};
        }

        private static boolean validateTensor(Map<String, NodeInfo> inputInfo, String name) {
            NodeInfo nodeInfo = inputInfo.get(name);
            if (nodeInfo == null) {
                return false;
            }
            return nodeInfo.getInfo() instanceof TensorInfo;
        }

        private static int resolveFixedSequenceLength(NodeInfo nodeInfo) {
            if (nodeInfo == null || !(nodeInfo.getInfo() instanceof TensorInfo)) {
                return -1;
            }
            long[] shape = ((TensorInfo) nodeInfo.getInfo()).getShape();
            if (shape == null || shape.length < 2) {
                return -1;
            }
            long sequenceLength = shape[1];
            return sequenceLength > 0 && sequenceLength <= Integer.MAX_VALUE
                    ? (int) sequenceLength
                    : -1;
        }

        private static long[] padToFixedLength(long[] values, int fixedLength, long fillValue) {
            if (values == null) {
                return fixedLength > 0 ? filledArray(fixedLength, fillValue) : new long[0];
            }
            if (fixedLength <= 0 || values.length == fixedLength) {
                return values;
            }
            if (values.length > fixedLength) {
                throw new IllegalArgumentException(
                        "Input length " + values.length + " exceeds fixed shape " + fixedLength
                );
            }
            long[] padded = filledArray(fixedLength, fillValue);
            System.arraycopy(values, 0, padded, 0, values.length);
            return padded;
        }

        private static long[] filledArray(int length, long fillValue) {
            long[] values = new long[length];
            if (fillValue != 0L) {
                Arrays.fill(values, fillValue);
            }
            return values;
        }
    }

    static final class PreparedInputs {
        final Map<String, Object> inputs;
        final int activeDecoderIndex;

        private PreparedInputs(Map<String, Object> inputs, int activeDecoderIndex) {
            this.inputs = inputs;
            this.activeDecoderIndex = activeDecoderIndex;
        }
    }
}
