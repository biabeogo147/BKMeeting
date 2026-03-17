package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

import java.util.ArrayList;
import java.util.List;

public class PassthroughPunctuationProcessor implements PunctuationProcessor {
    private final BpeTokenizer tokenizer;

    public PassthroughPunctuationProcessor(BpeTokenizer tokenizer) {
        this.tokenizer = tokenizer;
    }

    @Override
    public String processTokens(List<Integer> tokenIds) {
        return tokenizer == null ? "" : tokenizer.decode(tokenIds == null ? new ArrayList<>() : tokenIds);
    }
}
