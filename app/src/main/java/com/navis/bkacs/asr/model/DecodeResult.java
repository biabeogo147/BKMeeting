package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.TokenTimestamp;

import java.util.Collections;
import java.util.List;

public class DecodeResult {
    public final String text;
    public final List<TokenTimestamp> tokens;

    public DecodeResult(String text, List<TokenTimestamp> tokens) {
        this.text = text;
        this.tokens = tokens == null ? Collections.emptyList() : tokens;
    }
}
