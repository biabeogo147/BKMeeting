package com.navis.bkacs.asr.postprocess;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TextPostProcessor {
    private final RecognizerConfig.PostProcessConfig config;
    private final BpeTokenizer tokenizer;

    public TextPostProcessor(RecognizerConfig.PostProcessConfig config, BpeTokenizer tokenizer) {
        this.config = config;
        this.tokenizer = tokenizer;
    }

    public String process(List<Integer> tokenIds) {
        return "";
    }
}
