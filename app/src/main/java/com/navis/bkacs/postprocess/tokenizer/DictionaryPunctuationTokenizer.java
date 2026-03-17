package com.navis.bkacs.postprocess.tokenizer;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DictionaryPunctuationTokenizer implements PunctuationTokenizer {
    private static final String TAG = "PuncTokenizer";
    private static final String WORD_BOUNDARY = "\u2581";
    private static final Pattern TEXT_TOKEN_PATTERN = Pattern.compile("\\p{L}+|\\p{N}+|[^\\s\\p{L}\\p{N}]");

    private final Map<String, Integer> tokenToId;
    private final List<String> idToToken;
    private final Set<Integer> specialTokenIds;
    private final int padTokenId;
    private final int eosTokenId;
    private final int decoderStartTokenId;
    private final int maxSourceLength;
    private final int unkTokenId;

    public DictionaryPunctuationTokenizer(Map<String, Integer> tokenToId,
                                          List<String> idToToken,
                                          Set<Integer> specialTokenIds,
                                          int padTokenId,
                                          int eosTokenId,
                                          int decoderStartTokenId,
                                          int maxSourceLength,
                                          int unkTokenId) {
        this.tokenToId = tokenToId;
        this.idToToken = idToToken;
        this.specialTokenIds = specialTokenIds;
        this.padTokenId = padTokenId;
        this.eosTokenId = eosTokenId;
        this.decoderStartTokenId = decoderStartTokenId;
        this.maxSourceLength = maxSourceLength;
        this.unkTokenId = unkTokenId;
    }

    public static DictionaryPunctuationTokenizer loadFromPaths(String dictionaryPath,
                                                               String tokenizerConfigPath,
                                                               String configPath,
                                                               String generationConfigPath,
                                                               String specialTokensMapPath) throws Exception {
        Map<String, Integer> tokenToId = new HashMap<>();
        List<String> idToToken = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(dictionaryPath), StandardCharsets.UTF_8))) {
            String line;
            int index = 0;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                int separator = line.lastIndexOf(' ');
                String token = separator > 0 ? line.substring(0, separator) : line;
                tokenToId.put(token, index++);
                idToToken.add(token);
            }
        }

        JSONObject tokenizerConfig = readJsonFile(tokenizerConfigPath);
        JSONObject config = readJsonFile(configPath);
        JSONObject generationConfig = readJsonFile(generationConfigPath);

        int padTokenId = readInt(config, "pad_token_id",
                readInt(generationConfig, "pad_token_id", 1));
        int eosTokenId = readIntOrArray(config, "eos_token_id",
                readIntOrArray(generationConfig, "eos_token_id", 2));
        int decoderStartTokenId = readInt(generationConfig, "decoder_start_token_id", eosTokenId);
        int maxSourceLength = readInt(tokenizerConfig, "model_max_length",
                readInt(config, "max_position_embeddings", 512));
        int unkTokenId = resolveTokenId(tokenizerConfig, config, tokenToId, "unk_token", 3);

        Set<Integer> specialTokenIds = new LinkedHashSet<>();
        specialTokenIds.add(padTokenId);
        specialTokenIds.add(eosTokenId);
        specialTokenIds.add(decoderStartTokenId);
        specialTokenIds.add(unkTokenId);
        if (specialTokensMapPath != null && !specialTokensMapPath.isEmpty()) {
            JSONObject specialTokens = readJsonFile(specialTokensMapPath);
            JSONArray names = specialTokens.names();
            for (int i = 0; names != null && i < names.length(); i++) {
                String key = names.optString(i, "");
                if (key.isEmpty()) {
                    continue;
                }
                JSONObject descriptor = specialTokens.optJSONObject(key);
                if (descriptor == null) {
                    continue;
                }
                String token = descriptor.optString("content", "");
                Integer tokenId = tokenToId.get(token);
                if (tokenId != null) {
                    specialTokenIds.add(tokenId);
                }
            }
        }

        return new DictionaryPunctuationTokenizer(
                tokenToId,
                idToToken,
                specialTokenIds,
                padTokenId,
                eosTokenId,
                decoderStartTokenId,
                maxSourceLength,
                unkTokenId
        );
    }

    @Override
    public long[] encode(String text, int maxLength) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            return new long[]{eosTokenId};
        }

        int effectiveMaxLength = Math.max(1, Math.min(maxLength, maxSourceLength));
        List<Integer> ids = new ArrayList<>();
        Matcher matcher = TEXT_TOKEN_PATTERN.matcher(normalized);
        while (matcher.find() && ids.size() < effectiveMaxLength - 1) {
            appendEncodedToken(matcher.group(), ids, effectiveMaxLength - 1);
        }
        ids.add(eosTokenId);

        long[] result = new long[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            result[i] = ids.get(i);
        }
        return result;
    }

    @Override
    public String decode(List<Integer> tokenIds) {
        StringBuilder builder = new StringBuilder();
        for (int tokenId : tokenIds) {
            if (tokenId < 0 || tokenId >= idToToken.size() || specialTokenIds.contains(tokenId)) {
                continue;
            }
            String piece = idToToken.get(tokenId);
            if (piece.startsWith(WORD_BOUNDARY)) {
                if (builder.length() > 0) {
                    builder.append(' ');
                }
                builder.append(piece.substring(WORD_BOUNDARY.length()));
            } else {
                builder.append(piece);
            }
        }
        return cleanupDecodedText(builder.toString());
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

    private void appendEncodedToken(String token, List<Integer> ids, int maxPieces) {
        if (token == null || token.isEmpty()) {
            return;
        }

        if (isPunctuationToken(token)) {
            Integer punctuationId = firstMatchingId(token, WORD_BOUNDARY + token);
            if (punctuationId != null) {
                ids.add(punctuationId);
                return;
            }
        }

        String remaining = token;
        boolean firstPiece = true;
        while (!remaining.isEmpty() && ids.size() < maxPieces) {
            Match match = longestMatch(remaining, firstPiece);
            if (match == null) {
                ids.add(unkTokenId);
                return;
            }
            ids.add(match.tokenId);
            remaining = remaining.substring(match.consumedChars);
            firstPiece = false;
        }
    }

    private Match longestMatch(String remaining, boolean firstPiece) {
        for (int len = remaining.length(); len > 0; len--) {
            String candidate = remaining.substring(0, len);
            Integer match = firstMatchingId(
                    (firstPiece ? WORD_BOUNDARY : "") + candidate,
                    (firstPiece ? WORD_BOUNDARY : "") + candidate.toLowerCase(Locale.ROOT),
                    candidate,
                    candidate.toLowerCase(Locale.ROOT)
            );
            if (match != null) {
                return new Match(match, len);
            }
        }
        return null;
    }

    private Integer firstMatchingId(String... candidates) {
        for (String candidate : candidates) {
            Integer tokenId = tokenToId.get(candidate);
            if (tokenId != null) {
                return tokenId;
            }
        }
        return null;
    }

    private static boolean isPunctuationToken(String token) {
        return token.length() == 1 && !Character.isLetterOrDigit(token.charAt(0));
    }

    private static String normalize(String text) {
        return text == null ? "" : text.trim().replaceAll("\\s+", " ");
    }

    private static String cleanupDecodedText(String text) {
        return text
                .replaceAll("\\s+([,.:;!?%])", "$1")
                .replaceAll("\\(\\s+", "(")
                .replaceAll("\\s+\\)", ")")
                .replaceAll("\\s{2,}", " ")
                .trim();
    }

    private static JSONObject readJsonFile(String path) throws Exception {
        if (path == null || path.isEmpty()) {
            return new JSONObject();
        }
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.length() == 0 ? new JSONObject() : new JSONObject(builder.toString());
    }

    private static int readInt(JSONObject node, String key, int fallback) {
        if (node == null) {
            return fallback;
        }
        return node.optInt(key, fallback);
    }

    private static int readIntOrArray(JSONObject node, String key, int fallback) {
        if (node == null || !node.has(key)) {
            return fallback;
        }
        Object value = node.opt(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            return array.length() > 0 ? array.optInt(0, fallback) : fallback;
        }
        return fallback;
    }

    private static int resolveTokenId(JSONObject tokenizerConfig,
                                      JSONObject config,
                                      Map<String, Integer> tokenToId,
                                      String tokenField,
                                      int fallback) {
        String token = tokenizerConfig == null ? "" : tokenizerConfig.optString(tokenField, "");
        if (token.isEmpty()) {
            token = config == null ? "" : config.optString(tokenField, "");
        }
        Integer tokenId = tokenToId.get(token);
        if (tokenId == null) {
            Log.w(TAG, "Cannot resolve token id for " + tokenField + ", using fallback " + fallback);
            return fallback;
        }
        return tokenId;
    }

    private static final class Match {
        private final int tokenId;
        private final int consumedChars;

        private Match(int tokenId, int consumedChars) {
            this.tokenId = tokenId;
            this.consumedChars = consumedChars;
        }
    }
}
