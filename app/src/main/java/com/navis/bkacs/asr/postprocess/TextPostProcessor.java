package com.navis.bkacs.asr.postprocess;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TextPostProcessor {
    private final RecognizerConfig.PostProcessConfig config;
    private final BpeTokenizer tokenizer;

    public TextPostProcessor(RecognizerConfig.PostProcessConfig config, BpeTokenizer tokenizer) {
        this.config = config;
        this.tokenizer = tokenizer;
    }

    public String process(List<Integer> tokenIds) {
        if (tokenIds == null || tokenIds.isEmpty() || tokenizer == null || config == null || !config.enabled) {
            return tokenizer == null ? "" : tokenizer.decode(tokenIds == null ? new ArrayList<>() : tokenIds);
        }

        int tailCount = Math.max(1, Math.min(config.windowTokenCount, tokenIds.size()));
        int splitIndex = tokenIds.size() - tailCount;

        String headText = splitIndex > 0 ? tokenizer.decode(tokenIds.subList(0, splitIndex)) : "";
        String tailText = tokenizer.decode(tokenIds.subList(splitIndex, tokenIds.size()));

        String processedTail = applyHeuristicPunctuationAndCase(tailText, config.model.modelName);

        return (headText + " " + processedTail).trim();
    }

    private String applyHeuristicPunctuationAndCase(String rawText, String modelName) {
        String clean = rawText == null ? "" : rawText.trim();
        if (clean.isEmpty()) {
            return clean;
        }

        String normalized = clean.replaceAll("\\s+", " ");
        String result;

        if ("tourmii/vietnamese-punc-cap-denorm-v1".equals(modelName)) {
            result = normalizeVietnameseDenorm(normalized);
        } else {
            result = normalized;
        }

        result = uppercaseSentenceStart(result);

        if (!endsWithPunctuation(result)) {
            result = result + ".";
        }
        return result;
    }

    private String normalizeVietnameseDenorm(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower
                .replace("ko ", "không ")
                .replace("k ", "không ")
                .replace("dc ", "được ");
    }

    private String uppercaseSentenceStart(String text) {
        if (text.isEmpty()) {
            return text;
        }

        StringBuilder out = new StringBuilder(text.length());
        boolean shouldUpper = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (shouldUpper && Character.isLetter(c)) {
                out.append(Character.toUpperCase(c));
                shouldUpper = false;
            } else {
                out.append(c);
            }

            if (c == '.' || c == '!' || c == '?') {
                shouldUpper = true;
            }
        }
        return out.toString();
    }

    private boolean endsWithPunctuation(String text) {
        char last = text.charAt(text.length() - 1);
        return last == '.' || last == '!' || last == '?';
    }
}
