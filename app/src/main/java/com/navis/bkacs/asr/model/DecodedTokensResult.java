package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.TokenTimestamp;

import java.util.Collections;
import java.util.List;

public class DecodedTokensResult {
    public final List<Integer> tokenIds;
    public final String rawText;
    public final List<TokenTimestamp> tokens;

    public DecodedTokensResult(List<Integer> tokenIds, String rawText, List<TokenTimestamp> tokens) {
        this.tokenIds = tokenIds == null ? Collections.emptyList() : tokenIds;
        this.rawText = rawText == null ? "" : rawText;
        this.tokens = tokens == null ? Collections.emptyList() : tokens;
    }
}
