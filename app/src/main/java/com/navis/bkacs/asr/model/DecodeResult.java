package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.WordTimestamp;

import java.util.Collections;
import java.util.List;

public class DecodeResult {
    public final String text;
    public final List<WordTimestamp> words;

    public DecodeResult(String text, List<WordTimestamp> words) {
        this.text = text;
        this.words = words == null ? Collections.emptyList() : words;
    }
}
