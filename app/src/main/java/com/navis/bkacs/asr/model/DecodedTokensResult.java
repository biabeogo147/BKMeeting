package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.TokenTimestamp;

import java.util.Collections;
import java.util.List;

public class DecodedTokensResult {
    public final List<Integer> tokenIds;
    public final String rawText;
    public final List<TokenTimestamp> tokens;
    public final boolean successful;
    public final String failureCode;
    public final String failureMessage;

    public DecodedTokensResult(List<Integer> tokenIds, String rawText, List<TokenTimestamp> tokens) {
        this(tokenIds, rawText, tokens, true, "", "");
    }

    private DecodedTokensResult(
            List<Integer> tokenIds,
            String rawText,
            List<TokenTimestamp> tokens,
            boolean successful,
            String failureCode,
            String failureMessage
    ) {
        this.tokenIds = tokenIds == null ? Collections.emptyList() : tokenIds;
        this.rawText = rawText == null ? "" : rawText;
        this.tokens = tokens == null ? Collections.emptyList() : tokens;
        this.successful = successful;
        this.failureCode = failureCode == null ? "" : failureCode;
        this.failureMessage = failureMessage == null ? "" : failureMessage;
    }

    public static DecodedTokensResult empty() {
        return new DecodedTokensResult(Collections.emptyList(), "", Collections.emptyList());
    }

    public static DecodedTokensResult failure(String failureCode, String failureMessage) {
        return new DecodedTokensResult(
                Collections.emptyList(),
                "",
                Collections.emptyList(),
                false,
                failureCode,
                failureMessage
        );
    }

    public boolean hasFailure() {
        return !successful;
    }
}
