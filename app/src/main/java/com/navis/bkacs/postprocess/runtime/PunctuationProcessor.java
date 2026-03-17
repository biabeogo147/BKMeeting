package com.navis.bkacs.postprocess.runtime;

import java.util.List;

public interface PunctuationProcessor {
    String processTokens(List<Integer> tokenIds);
}
