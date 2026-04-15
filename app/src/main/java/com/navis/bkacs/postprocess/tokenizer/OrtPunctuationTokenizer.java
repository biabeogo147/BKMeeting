package com.navis.bkacs.postprocess.tokenizer;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.modelbundle.ModelBundleManifest;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.List;
import java.util.Map;

public final class OrtPunctuationTokenizer implements PunctuationTokenizer {
    interface SessionRunner {
        int[] encode(String text) throws Exception;
        String decode(long[] tokenizerIds) throws Exception;
    }

    private final int padTokenId;
    private final int eosTokenId;
    private final int decoderStartTokenId;
    private final int maxSourceLength;
    private final String inputTextCase;
    private final int[] tokenizerToModelIdMap;
    private final int[] modelToTokenizerIdMap;
    private final SessionRunner sessionRunner;

    public OrtPunctuationTokenizer(ModelBundleManifest manifest,
                                   OrtTokenizerSessionManager sessionManager,
                                   String tokenizerToModelIdMapPath,
                                   String modelToTokenizerIdMapPath) throws Exception {
        this(
                manifest,
                readIdMapFile(tokenizerToModelIdMapPath),
                readIdMapFile(modelToTokenizerIdMapPath),
                new OrtSessionRunner(sessionManager)
        );
    }

    OrtPunctuationTokenizer(ModelBundleManifest manifest,
                            int[] tokenizerToModelIdMap,
                            int[] modelToTokenizerIdMap,
                            SessionRunner sessionRunner) {
        this.padTokenId = manifest == null ? 1 : manifest.metadataInt("pad_token_id", 1);
        this.eosTokenId = manifest == null ? 2 : manifest.metadataInt("eos_token_id", 2);
        this.decoderStartTokenId = manifest == null ? 2 : manifest.metadataInt("decoder_start_token_id", 2);
        this.maxSourceLength = manifest == null ? 1024 : manifest.metadataInt("max_source_length", 1024);
        this.inputTextCase = manifest == null ? "" : manifest.metadataString("input_text_case", "");
        this.tokenizerToModelIdMap = tokenizerToModelIdMap;
        this.modelToTokenizerIdMap = modelToTokenizerIdMap;
        this.sessionRunner = sessionRunner;
    }

    @Override
    public long[] encode(String text, int maxLength) {
        String normalized = normalizeInputText(text);
        if (normalized.isEmpty()) {
            return new long[]{eosTokenId};
        }

        try {
            int[] tokenizerIds = sessionRunner.encode(normalized);
            if (tokenizerIds.length == 0) {
                return new long[]{eosTokenId};
            }

            int effectiveMaxLength = Math.max(1, Math.min(maxLength, maxSourceLength));
            int outputLength = Math.min(tokenizerIds.length, effectiveMaxLength);
            long[] modelIds = new long[outputLength];
            for (int index = 0; index < outputLength; index++) {
                int tokenizerId = tokenizerIds[index];
                modelIds[index] = tokenizerId >= 0 && tokenizerId < tokenizerToModelIdMap.length
                        ? tokenizerToModelIdMap[tokenizerId]
                        : 3;
            }
            if (tokenizerIds.length > outputLength) {
                modelIds[outputLength - 1] = eosTokenId;
            }
            return modelIds;
        } catch (Exception e) {
            return new long[]{eosTokenId};
        }
    }

    @Override
    public String decode(List<Integer> tokenIds) {
        if (tokenIds == null || tokenIds.isEmpty()) {
            return "";
        }

        long[] tokenizerIds = new long[tokenIds.size()];
        for (int index = 0; index < tokenIds.size(); index++) {
            int modelId = tokenIds.get(index);
            tokenizerIds[index] = modelId >= 0 && modelId < modelToTokenizerIdMap.length
                    ? modelToTokenizerIdMap[modelId]
                    : 3;
        }

        try {
            String decoded = sessionRunner.decode(tokenizerIds);
            return decoded == null ? "" : decoded.trim();
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    public int getPadTokenId() {
        return padTokenId;
    }

    @Override
    public int getEosTokenId() {
        return eosTokenId;
    }

    @Override
    public int getDecoderStartTokenId() {
        return decoderStartTokenId;
    }

    @Override
    public int getMaxSourceLength() {
        return maxSourceLength;
    }

    private String normalizeInputText(String text) {
        String normalized = text == null ? "" : text.trim();
        if (normalized.isEmpty()) {
            return "";
        }
        if ("lower".equalsIgnoreCase(inputTextCase)) {
            return normalized.toLowerCase(Locale.ROOT);
        }
        return normalized;
    }

    private static int[] readIdMapFile(String path) throws Exception {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }

        JSONArray payload = new JSONArray(builder.toString());
        int[] values = new int[payload.length()];
        for (int index = 0; index < payload.length(); index++) {
            values[index] = payload.optInt(index, 3);
        }
        return values;
    }

    private static final class OrtSessionRunner implements SessionRunner {
        private final OrtTokenizerSessionManager sessionManager;

        private OrtSessionRunner(OrtTokenizerSessionManager sessionManager) {
            this.sessionManager = sessionManager;
        }

        @Override
        public int[] encode(String text) throws Exception {
            OrtSession encodeSession = sessionManager.getEncodeSession();
            try (OnnxTensor inputTensor = OnnxTensor.createTensor(
                    sessionManager.getEnvironment(),
                    new String[]{text});
                 OrtSession.Result result = encodeSession.run(Map.of("inputs", inputTensor))) {
                return toIntArray(result.get(0).getValue());
            }
        }

        @Override
        public String decode(long[] tokenizerIds) throws Exception {
            OrtSession decodeSession = sessionManager.getDecodeSession();
            try (OnnxTensor inputTensor = OnnxTensor.createTensor(
                    sessionManager.getEnvironment(),
                    tokenizerIds);
                 OrtSession.Result result = decodeSession.run(Map.of("ids", inputTensor))) {
                return toSingleString(result.get(0).getValue());
            }
        }

        private static int[] toIntArray(Object value) {
            if (value instanceof int[]) {
                return (int[]) value;
            }
            if (value instanceof long[]) {
                long[] input = (long[]) value;
                int[] output = new int[input.length];
                for (int index = 0; index < input.length; index++) {
                    output[index] = (int) input[index];
                }
                return output;
            }
            if (value instanceof int[][]) {
                int[][] input = (int[][]) value;
                return input.length == 0 ? new int[0] : input[0];
            }
            if (value instanceof long[][]) {
                long[][] input = (long[][]) value;
                long[] first = input.length == 0 ? new long[0] : input[0];
                int[] output = new int[first.length];
                for (int index = 0; index < first.length; index++) {
                    output[index] = (int) first[index];
                }
                return output;
            }
            throw new IllegalArgumentException("Unsupported tokenizer encode output: " + value);
        }

        private static String toSingleString(Object value) {
            if (value instanceof String[]) {
                String[] output = (String[]) value;
                return output.length == 0 ? "" : output[0];
            }
            if (value instanceof String) {
                return (String) value;
            }
            throw new IllegalArgumentException("Unsupported tokenizer decode output: " + value);
        }
    }
}
