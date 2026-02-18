package com.navis.bkacs.asr.vad;

import com.navis.bkacs.asr.audio.AudioFrame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SegmentAssembler {
    private final List<AudioFrame> frames = new ArrayList<>();

    public void append(AudioFrame frame) {
        frames.add(frame);
    }

    public boolean isEmpty() {
        return frames.isEmpty();
    }

    public List<AudioFrame> snapshot() {
        return Collections.unmodifiableList(frames);
    }

    public void clear() {
        frames.clear();
    }
}
