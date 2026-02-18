package com.navis.bkacs.asr.audio;

public class AudioFrame {
    public final short[] samples;
    public final int sampleRate;
    public final int channels;
    public final long captureTimeMs;

    public AudioFrame(short[] samples, int sampleRate, int channels, long captureTimeMs) {
        this.samples = samples;
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.captureTimeMs = captureTimeMs;
    }
}
