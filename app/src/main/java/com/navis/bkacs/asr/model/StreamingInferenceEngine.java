package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.api.WordTimestamp;
import com.navis.bkacs.asr.audio.AudioFrame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class StreamingInferenceEngine {
    private static final int SAMPLE_RATE = 16000;

    private final RecognizerConfig.InferenceConfig config;
    private long segmentStartMs = -1L;
    private long segmentEndMs = -1L;
    private int totalSamples = 0;

    public StreamingInferenceEngine(RecognizerConfig.InferenceConfig config) {
        this.config = config;
    }

    public void acceptAudioChunk(AudioFrame frame) {
        if (segmentStartMs < 0) {
            segmentStartMs = frame.captureTimeMs;
        }
        segmentEndMs = frame.captureTimeMs;
        totalSamples += frame.samples.length;
    }

    public DecodeResult decodePartial() {
        if (totalSamples <= 0) {
            return new DecodeResult("", Collections.emptyList());
        }

        double seconds = (double) totalSamples / SAMPLE_RATE;
        String text = String.format(Locale.US, "partial %.2fs", seconds);
        return new DecodeResult(text, buildWordTimestamps(text));
    }

    public DecodeResult finalizeSegment() {
        if (totalSamples <= 0) {
            return new DecodeResult("", Collections.emptyList());
        }

        double seconds = (double) totalSamples / SAMPLE_RATE;
        String text = String.format(Locale.US, "final %.2fs", seconds);
        DecodeResult result = new DecodeResult(text, buildWordTimestamps(text));
        resetSegment();
        return result;
    }

    public void resetSegment() {
        segmentStartMs = -1L;
        segmentEndMs = -1L;
        totalSamples = 0;
    }

    private List<WordTimestamp> buildWordTimestamps(String text) {
        if (!config.enableWordTimestamps || segmentStartMs < 0 || segmentEndMs < segmentStartMs || text.isEmpty()) {
            return Collections.emptyList();
        }

        String[] words = text.split("\\s+");
        if (words.length == 0) {
            return Collections.emptyList();
        }

        long total = Math.max(1L, segmentEndMs - segmentStartMs);
        long slot = Math.max(1L, total / words.length);
        List<WordTimestamp> out = new ArrayList<>(words.length);
        long cursor = segmentStartMs;
        for (int i = 0; i < words.length; i++) {
            long start = cursor;
            long end = (i == words.length - 1) ? segmentEndMs : Math.min(segmentEndMs, cursor + slot);
            out.add(new WordTimestamp(words[i], start, end));
            cursor = end;
        }
        return out;
    }
}
