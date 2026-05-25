package com.navis.bkacs.postprocess.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class PunctuationTextSegmentation {
    private PunctuationTextSegmentation() {
    }

    static TailWindowPlan tailWindow(String rawText, int tailTokenCount) {
        List<String> tokens = tokenize(rawText);
        if (tokens.isEmpty()) {
            return new TailWindowPlan("", "");
        }

        int effectiveTailCount = Math.max(1, tailTokenCount);
        if (tokens.size() <= effectiveTailCount) {
            String normalized = joinTokens(tokens, 0, tokens.size());
            return new TailWindowPlan("", normalized);
        }

        int splitIndex = tokens.size() - effectiveTailCount;
        return new TailWindowPlan(
                joinTokens(tokens, 0, splitIndex),
                joinTokens(tokens, splitIndex, tokens.size())
        );
    }

    static List<ChunkPlan> overlapChunks(String rawText, int chunkTokenCount, int overlapTokenCount) {
        List<String> tokens = tokenize(rawText);
        if (tokens.isEmpty()) {
            return Collections.emptyList();
        }

        int chunkSize = Math.max(1, chunkTokenCount);
        int overlapSize = Math.max(0, Math.min(overlapTokenCount, Math.max(0, chunkSize - 1)));
        int step = Math.max(1, chunkSize - overlapSize);
        List<ChunkPlan> chunks = new ArrayList<>();

        boolean firstChunk = true;
        for (int start = 0; start < tokens.size(); start += step) {
            int end = Math.min(tokens.size(), start + chunkSize);
            int currentOverlap = firstChunk ? 0 : Math.min(overlapSize, end - start);
            chunks.add(new ChunkPlan(
                    joinTokens(tokens, start, end),
                    currentOverlap
            ));
            if (end >= tokens.size()) {
                break;
            }
            firstChunk = false;
        }
        return chunks;
    }

    static String stitchChunkOutputs(List<ChunkResult> results) {
        if (results == null || results.isEmpty()) {
            return "";
        }

        String merged = normalizeWhitespace(results.get(0).punctuatedText);
        for (int index = 1; index < results.size(); index++) {
            ChunkResult result = results.get(index);
            String suffix = dropLeadingWords(result.punctuatedText, result.overlapTokenCount);
            if (suffix.isEmpty()) {
                continue;
            }
            if (merged.isEmpty()) {
                merged = suffix;
            } else {
                merged = merged + " " + suffix;
            }
            merged = normalizeWhitespace(merged);
        }
        return merged;
    }

    private static String dropLeadingWords(String text, int wordCount) {
        String normalized = normalizeWhitespace(text);
        if (normalized.isEmpty() || wordCount <= 0) {
            return normalized;
        }

        int wordsSeen = 0;
        boolean inWord = false;
        for (int index = 0; index < normalized.length(); index++) {
            char current = normalized.charAt(index);
            if (Character.isLetterOrDigit(current)) {
                if (!inWord) {
                    inWord = true;
                    wordsSeen++;
                    if (wordsSeen > wordCount) {
                        return normalized.substring(index).trim();
                    }
                }
            } else {
                inWord = false;
            }
        }
        return "";
    }

    private static List<String> tokenize(String rawText) {
        String normalized = normalizeWhitespace(rawText);
        if (normalized.isEmpty()) {
            return Collections.emptyList();
        }
        String[] pieces = normalized.split("\\s+");
        List<String> tokens = new ArrayList<>(pieces.length);
        Collections.addAll(tokens, pieces);
        return tokens;
    }

    private static String joinTokens(List<String> tokens, int startInclusive, int endExclusive) {
        StringBuilder builder = new StringBuilder();
        for (int index = startInclusive; index < endExclusive; index++) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(tokens.get(index));
        }
        return builder.toString();
    }

    private static String normalizeWhitespace(String rawText) {
        if (rawText == null) {
            return "";
        }
        return rawText.trim().replaceAll("\\s+", " ");
    }

    static final class TailWindowPlan {
        final String prefixText;
        final String windowText;

        TailWindowPlan(String prefixText, String windowText) {
            this.prefixText = prefixText == null ? "" : prefixText;
            this.windowText = windowText == null ? "" : windowText;
        }

        String mergePromotedWindow(String punctuatedWindowText) {
            String normalizedWindow = normalizeWhitespace(punctuatedWindowText);
            if (prefixText.isEmpty()) {
                return normalizedWindow;
            }
            if (normalizedWindow.isEmpty()) {
                return prefixText;
            }
            return prefixText + " " + normalizedWindow;
        }
    }

    static final class ChunkPlan {
        final String windowText;
        final int overlapTokenCount;

        ChunkPlan(String windowText, int overlapTokenCount) {
            this.windowText = windowText == null ? "" : windowText;
            this.overlapTokenCount = Math.max(0, overlapTokenCount);
        }
    }

    static final class ChunkResult {
        final String rawWindowText;
        final String punctuatedText;
        final int overlapTokenCount;

        ChunkResult(String rawWindowText, String punctuatedText, int overlapTokenCount) {
            this.rawWindowText = rawWindowText == null ? "" : rawWindowText;
            this.punctuatedText = punctuatedText == null ? "" : punctuatedText;
            this.overlapTokenCount = Math.max(0, overlapTokenCount);
        }
    }
}
