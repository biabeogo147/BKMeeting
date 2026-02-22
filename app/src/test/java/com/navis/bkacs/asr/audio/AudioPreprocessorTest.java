package com.navis.bkacs.asr.audio;

import com.navis.bkacs.asr.api.RecognizerConfig;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/**
 * Unit tests for AudioPreprocessor.
 * Tests pass-through behavior and lifecycle methods.
 * Note: AEC/NS/AGC tests require Android runtime and are in androidTest.
 */
public class AudioPreprocessorTest {

    private AudioPreprocessor preprocessor;

    @Before
    public void setUp() {
        RecognizerConfig.PreprocessConfig config = new RecognizerConfig.PreprocessConfig();
        preprocessor = new AudioPreprocessor(config);
    }

    @Test
    public void process_passThrough() {
        short[] samples = new short[]{100, 200, 300};
        AudioFrame inputFrame = new AudioFrame(samples, 16000, 1, 1000L);

        AudioFrame outputFrame = preprocessor.process(inputFrame);

        // Should return the same frame (pass-through)
        Assert.assertSame(inputFrame, outputFrame);
        Assert.assertArrayEquals(samples, outputFrame.samples);
        Assert.assertEquals(16000, outputFrame.sampleRate);
        Assert.assertEquals(1000L, outputFrame.captureTimeMs);
    }

    @Test
    public void process_nullFrame() {
        // Should handle null gracefully (pass-through)
        AudioFrame result = preprocessor.process(null);
        Assert.assertNull(result);
    }

    @Test
    public void release_safeWhenNeverAttached() {
        // Should not throw when release() called before attach()
        RecognizerConfig.PreprocessConfig config = new RecognizerConfig.PreprocessConfig();
        AudioPreprocessor prep = new AudioPreprocessor(config);

        try {
            prep.release();
            // Success - no exception thrown
        } catch (Exception e) {
            Assert.fail("release() should be safe when never attached: " + e.getMessage());
        }
    }

    @Test
    public void release_idempotent() {
        // Multiple release calls should be safe
        RecognizerConfig.PreprocessConfig config = new RecognizerConfig.PreprocessConfig();
        AudioPreprocessor prep = new AudioPreprocessor(config);

        try {
            prep.release();
            prep.release();  // Second call should not fail
            prep.release();  // Third call should not fail
        } catch (Exception e) {
            Assert.fail("Multiple release() calls should be safe: " + e.getMessage());
        }
    }

    @Test
    public void constructor_acceptsAllEffectConfigs() {
        // Test with various combinations of AEC/NS/AGC flags
        RecognizerConfig.PreprocessConfig configAllOn = new RecognizerConfig.PreprocessConfig(true, true, true);
        RecognizerConfig.PreprocessConfig configAllOff = new RecognizerConfig.PreprocessConfig(false, false, false);
        RecognizerConfig.PreprocessConfig configMixed = new RecognizerConfig.PreprocessConfig(true, false, true);

        AudioPreprocessor prepAllOn = new AudioPreprocessor(configAllOn);
        AudioPreprocessor prepAllOff = new AudioPreprocessor(configAllOff);
        AudioPreprocessor prepMixed = new AudioPreprocessor(configMixed);

        // All should be created successfully
        Assert.assertNotNull(prepAllOn);
        Assert.assertNotNull(prepAllOff);
        Assert.assertNotNull(prepMixed);

        // Process should work with all configs
        AudioFrame frame = new AudioFrame(new short[]{100}, 16000, 1, 0L);
        Assert.assertSame(frame, prepAllOn.process(frame));
        Assert.assertSame(frame, prepAllOff.process(frame));
        Assert.assertSame(frame, prepMixed.process(frame));
    }

    @Test
    public void process_multipleCalls() {
        AudioFrame frame1 = new AudioFrame(new short[]{100}, 16000, 1, 0L);
        AudioFrame frame2 = new AudioFrame(new short[]{200}, 16000, 1, 20L);
        AudioFrame frame3 = new AudioFrame(new short[]{300}, 16000, 1, 40L);

        Assert.assertSame(frame1, preprocessor.process(frame1));
        Assert.assertSame(frame2, preprocessor.process(frame2));
        Assert.assertSame(frame3, preprocessor.process(frame3));
    }
}
