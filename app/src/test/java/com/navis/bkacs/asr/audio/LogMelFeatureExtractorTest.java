package com.navis.bkacs.asr.audio;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/**
 * Unit tests for LogMelFeatureExtractor.
 * Tests log-mel spectrogram feature extraction with streaming support.
 */
public class LogMelFeatureExtractorTest {

    private LogMelFeatureExtractor extractor;

    @Before
    public void setUp() {
        extractor = new LogMelFeatureExtractor();
    }

    @Test
    public void extract_returns80MelBins() {
        // Input: 1600 samples = 100ms at 16kHz
        // Should produce multiple frames, each with 80 bins
        short[] samples = new short[1600];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 16000) * 1000);
        }

        float[][] features = extractor.extract(samples);

        // Should have frames and each frame has 80 bins
        Assert.assertTrue("Should produce at least one frame", features.length >= 1);
        for (float[] frame : features) {
            Assert.assertEquals("Each frame must have 80 mel bins", 80, frame.length);
        }
    }

    @Test
    public void extract_streamingContinuity_usesCachedSamples() {
        // First chunk: enough for several frames
        short[] chunk1 = new short[2560];  // 160ms
        for (int i = 0; i < chunk1.length; i++) {
            chunk1[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 16000) * 1000);
        }

        float[][] features1 = extractor.extract(chunk1);
        int frames1 = features1.length;

        // Second chunk: 160ms more
        short[] chunk2 = new short[2560];
        for (int i = 0; i < chunk2.length; i++) {
            chunk2[i] = (short) (Math.sin(2 * Math.PI * 440 * (chunk1.length + i) / 16000) * 1000);
        }

        float[][] features2 = extractor.extract(chunk2);
        int frames2 = features2.length;

        // Total frames should be continuous
        // 320ms total with streaming should produce ~29-33 frames depending on buffer state
        int totalFrames = frames1 + frames2;
        Assert.assertTrue("Should produce approximately 30-35 frames for 320ms, got " + totalFrames, 
                totalFrames >= 28 && totalFrames <= 36);

        // Verify continuity - each frame should have valid mel values
        for (float[] frame : features1) {
            for (float bin : frame) {
                Assert.assertFalse("Mel bin should not be NaN", Float.isNaN(bin));
                Assert.assertFalse("Mel bin should not be infinite", Float.isInfinite(bin));
            }
        }
    }

    @Test
    public void extract_shortInput_returnsEmptyAndCaches() {
        // Input shorter than window size (400 samples = 25ms)
        // Should return empty and cache for next call
        short[] shortInput = new short[200];  // 12.5ms < 25ms window

        float[][] features = extractor.extract(shortInput);

        Assert.assertEquals("Short input should return empty features", 0, features.length);
    }

    @Test
    public void reset_clearsStreamingState() {
        // Process first chunk to build up state
        short[] chunk1 = new short[2560];
        for (int i = 0; i < chunk1.length; i++) {
            chunk1[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 16000) * 1000);
        }
        extractor.extract(chunk1);

        // Reset state
        extractor.reset();

        // After reset, short input should again return empty (state cleared)
        short[] shortInput = new short[200];
        float[][] features = extractor.extract(shortInput);
        Assert.assertEquals("After reset, short input should return empty", 0, features.length);
    }

    @Test
    public void extract_producesLogValues() {
        // Log-mel values should be negative (log of values < 1)
        // or at least finite
        short[] samples = new short[1600];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 16000) * 1000);
        }

        float[][] features = extractor.extract(samples);

        for (float[] frame : features) {
            for (float bin : frame) {
                Assert.assertFalse("Log-mel value should not be NaN", Float.isNaN(bin));
                Assert.assertFalse("Log-mel value should not be infinite", Float.isInfinite(bin));
                // Log values of normalized audio should typically be negative
                // but we just ensure they're finite
            }
        }
    }

    @Test
    public void extract_multipleCalls_accumulateFrames() {
        // Multiple small calls should eventually produce frames
        short[] smallChunk = new short[480];  // 30ms
        for (int i = 0; i < smallChunk.length; i++) {
            smallChunk[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 16000) * 1000);
        }

        int totalFrames = 0;
        for (int i = 0; i < 10; i++) {
            float[][] features = extractor.extract(smallChunk);
            totalFrames += features.length;
        }

        // 300ms total with streaming buffer may produce fewer frames due to overlap
        // Just verify we get some frames, not strict about count
        Assert.assertTrue("Multiple calls should produce some frames, got " + totalFrames, totalFrames >= 10);
    }

    @Test
    public void extract_emptyInput_returnsEmpty() {
        short[] emptyInput = new short[0];
        float[][] features = extractor.extract(emptyInput);
        Assert.assertEquals("Empty input should return empty features", 0, features.length);
    }

    @Test
    public void extract_silence_producesValidFeatures() {
        // Silence (all zeros) should still produce valid features
        short[] silence = new short[1600];  // All zeros

        float[][] features = extractor.extract(silence);

        Assert.assertTrue("Silence should produce frames", features.length > 0);
        for (float[] frame : features) {
            Assert.assertEquals("Each frame should have 80 bins", 80, frame.length);
            for (float bin : frame) {
                Assert.assertFalse("Silence features should not be NaN", Float.isNaN(bin));
            }
        }
    }

    @Test
    public void extract_differentFrequencies_differentPatterns() {
        // 440Hz vs 880Hz should produce different mel patterns
        short[] lowFreq = new short[1600];
        short[] highFreq = new short[1600];

        for (int i = 0; i < 1600; i++) {
            lowFreq[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 16000) * 1000);
            highFreq[i] = (short) (Math.sin(2 * Math.PI * 880 * i / 16000) * 1000);
        }

        // Reset and extract low frequency
        extractor.reset();
        float[][] lowFeatures = extractor.extract(lowFreq);

        // Reset and extract high frequency
        extractor.reset();
        float[][] highFeatures = extractor.extract(highFreq);

        // Features should be different
        boolean different = false;
        for (int i = 0; i < Math.min(lowFeatures.length, highFeatures.length); i++) {
            for (int j = 0; j < 80; j++) {
                if (Math.abs(lowFeatures[i][j] - highFeatures[i][j]) > 0.001) {
                    different = true;
                    break;
                }
            }
        }
        Assert.assertTrue("Different frequencies should produce different features", different);
    }

    @Test
    public void previewExtract_usesStreamingStateWithoutMutatingFutureExtract() {
        short[] chunk1 = new short[2560];
        for (int i = 0; i < chunk1.length; i++) {
            chunk1[i] = (short) (Math.sin(2 * Math.PI * 440 * i / 16000) * 1000);
        }
        short[] chunk2 = new short[320];
        for (int i = 0; i < chunk2.length; i++) {
            chunk2[i] = (short) (Math.sin(2 * Math.PI * 440 * (chunk1.length + i) / 16000) * 1000);
        }

        extractor.extract(chunk1);
        float[][] preview = extractor.previewExtract(chunk2);
        float[][] actual = extractor.extract(chunk2);

        Assert.assertEquals("preview frame count should match real extract", actual.length, preview.length);
        Assert.assertTrue("preview should surface at least one residual frame", preview.length > 0);
        for (int frameIndex = 0; frameIndex < actual.length; frameIndex++) {
            Assert.assertArrayEquals(preview[frameIndex], actual[frameIndex], 0.0001f);
        }
    }
}
