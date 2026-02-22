package com.navis.bkacs.asr.audio;

import org.junit.Assert;
import org.junit.Test;

/**
 * Unit tests for AudioFrame.
 * Tests immutability and field access.
 */
public class AudioFrameTest {

    @Test
    public void constructor_setsAllFields() {
        short[] samples = new short[]{100, 200, 300, 400};
        long captureTime = System.currentTimeMillis();

        AudioFrame frame = new AudioFrame(samples, 16000, 1, captureTime);

        Assert.assertArrayEquals(samples, frame.samples);
        Assert.assertEquals(16000, frame.sampleRate);
        Assert.assertEquals(1, frame.channels);
        Assert.assertEquals(captureTime, frame.captureTimeMs);
    }

    @Test
    public void fields_areFinal() {
        // Fields are declared final, so they cannot be reassigned
        // This test documents the immutability contract
        short[] samples = new short[]{100, 200};
        AudioFrame frame = new AudioFrame(samples, 16000, 1, 1000L);

        // Verify values cannot be changed (compile-time check via final keyword)
        Assert.assertEquals(16000, frame.sampleRate);
        Assert.assertEquals(1, frame.channels);
        Assert.assertEquals(1000L, frame.captureTimeMs);
    }

    @Test
    public void constructor_emptySamples() {
        short[] emptySamples = new short[0];
        AudioFrame frame = new AudioFrame(emptySamples, 16000, 1, 0L);

        Assert.assertEquals(0, frame.samples.length);
        Assert.assertEquals(16000, frame.sampleRate);
    }

    @Test
    public void constructor_nullSamplesAllowed() {
        // Note: If null samples are passed, they should be stored as-is
        // (The class doesn't do null checking, this documents the behavior)
        AudioFrame frame = new AudioFrame(null, 16000, 1, 0L);

        Assert.assertNull(frame.samples);
    }

    @Test
    public void constructor_variousSampleRates() {
        short[] samples = new short[]{100};

        AudioFrame frame8k = new AudioFrame(samples, 8000, 1, 0L);
        AudioFrame frame16k = new AudioFrame(samples, 16000, 1, 0L);
        AudioFrame frame48k = new AudioFrame(samples, 48000, 1, 0L);

        Assert.assertEquals(8000, frame8k.sampleRate);
        Assert.assertEquals(16000, frame16k.sampleRate);
        Assert.assertEquals(48000, frame48k.sampleRate);
    }

    @Test
    public void constructor_stereoSupported() {
        short[] samples = new short[]{100, 200};

        AudioFrame mono = new AudioFrame(samples, 16000, 1, 0L);
        AudioFrame stereo = new AudioFrame(samples, 16000, 2, 0L);

        Assert.assertEquals(1, mono.channels);
        Assert.assertEquals(2, stereo.channels);
    }

    @Test
    public void captureTimeMs_variousValues() {
        short[] samples = new short[]{100};

        AudioFrame frame1 = new AudioFrame(samples, 16000, 1, 0L);
        AudioFrame frame2 = new AudioFrame(samples, 16000, 1, Long.MAX_VALUE);
        AudioFrame frame3 = new AudioFrame(samples, 16000, 1, System.currentTimeMillis());

        Assert.assertEquals(0L, frame1.captureTimeMs);
        Assert.assertEquals(Long.MAX_VALUE, frame2.captureTimeMs);
        Assert.assertTrue(frame3.captureTimeMs > 0);
    }

    @Test
    public void samplesArray_notCopied() {
        // The samples array is stored by reference, not copied
        short[] samples = new short[]{100, 200, 300};
        AudioFrame frame = new AudioFrame(samples, 16000, 1, 0L);

        // Modifying original array affects frame (documenting the behavior)
        samples[0] = 999;
        Assert.assertEquals(999, frame.samples[0]);
    }
}
