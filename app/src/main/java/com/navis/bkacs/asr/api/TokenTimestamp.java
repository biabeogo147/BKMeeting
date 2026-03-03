package com.navis.bkacs.asr.api;

public class TokenTimestamp {
    private final String token;
    private final long startMs;
    private final long endMs;

    public TokenTimestamp(String token, long startMs, long endMs) {
        this.token = token;
        this.startMs = startMs;
        this.endMs = endMs;
    }

    public String getToken() {
        return token;
    }

    public long getStartMs() {
        return startMs;
    }

    public long getEndMs() {
        return endMs;
    }
}
