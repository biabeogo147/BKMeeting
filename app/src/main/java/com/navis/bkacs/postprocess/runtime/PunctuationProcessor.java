package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.model.DecodedTokensResult;

public interface PunctuationProcessor {
    String process(DecodedTokensResult decodedTokens);

    default void release() {
    }
}
