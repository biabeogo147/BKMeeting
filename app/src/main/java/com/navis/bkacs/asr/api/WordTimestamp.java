package com.navis.bkacs.asr.api;

public class WordTimestamp {
    private final String word;
    private final long startMs;
    private final long endMs;

    public WordTimestamp(String word, long startMs, long endMs) {
        this.word = word;
        this.startMs = startMs;
        this.endMs = endMs;
    }

    public String getWord() {
        return word;
    }

    public long getStartMs() {
        return startMs;
    }

    public long getEndMs() {
        return endMs;
    }
}
