package com.navis.bkacs.postprocess.tokenizer;

import java.util.List;

public interface PunctuationTokenizer {
    long[] encode(String text, int maxLength);
    String decode(List<Integer> tokenIds);
    int getPadTokenId();
    int getEosTokenId();
    int getDecoderStartTokenId();
    int getMaxSourceLength();
}
