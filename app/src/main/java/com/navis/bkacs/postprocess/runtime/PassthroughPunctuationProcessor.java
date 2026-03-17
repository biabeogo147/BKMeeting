package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.model.DecodedTokensResult;

public class PassthroughPunctuationProcessor implements PunctuationProcessor {
    @Override
    public String process(DecodedTokensResult decodedTokens) {
        return decodedTokens == null ? "" : decodedTokens.rawText;
    }
}
