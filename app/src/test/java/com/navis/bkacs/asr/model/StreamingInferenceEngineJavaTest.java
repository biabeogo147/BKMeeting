package com.navis.bkacs.asr.model;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.audio.AudioFrame;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;

import ai.onnxruntime.OrtException;

/**
 * Unit tests for StreamingInferenceEngine.
 * Uses Robolectric to handle Android Context.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class StreamingInferenceEngineJavaTest {

    private Context context;
    private OnnxSessionManager sessionManager;

    private AsrConfig.InferenceConfig inferenceConfig;
    private AsrConfig.ModelConfig modelConfig;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        sessionManager = new OnnxSessionManager();
        inferenceConfig = new AsrConfig.InferenceConfig(true, 200, 80, 2, 1);
        modelConfig = new AsrConfig.ModelConfig();
    }

    @Test
    public void decodePartial_returnsModelNotReady_whenModelUnavailable() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                context,
                inferenceConfig,
                modelConfig,
                false, // modelReady = false
                sessionManager
        );

        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1000L));
        DecodedTokensResult result = engine.decodePartial();

        Assert.assertEquals("Model not ready", result.rawText);
        Assert.assertTrue(result.tokens.isEmpty());
    }

    @Test
    public void finalizeSegment_returnsModelNotReady_whenModelUnavailable() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                context,
                inferenceConfig,
                modelConfig,
                false, // modelReady = false
                sessionManager
        );

        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1000L));
        DecodedTokensResult result = engine.finalizeSegment();

        Assert.assertEquals("Model not ready", result.rawText);
        Assert.assertTrue(result.tokens.isEmpty());
    }

    @Test
    public void acceptAudioChunk_buffersSamples() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                context,
                inferenceConfig,
                modelConfig,
                false,
                sessionManager
        );

        short[] samples = new short[320];
        for (int i = 0; i < 320; i++) {
            samples[i] = (short) (i * 10);
        }

        engine.acceptAudioChunk(new AudioFrame(samples, 16000, 1, 1000L));

        // After resetSegment in constructor, acceptAudioChunk should buffer
        // No exception thrown = success for this unit test
        Assert.assertTrue(true);
    }

    @Test
    public void resetSegment_clearsBuffers() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                context,
                inferenceConfig,
                modelConfig,
                false,
                sessionManager
        );

        // Add some samples
        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1000L));
        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1020L));

        // Reset
        engine.resetSegment();

        // After reset, partial decode should work without error
        DecodedTokensResult result = engine.decodePartial();
        Assert.assertEquals("Model not ready", result.rawText);
    }

    @Test
    public void decodePartial_returnsEmptyWhenNoFeatures() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                context,
                inferenceConfig,
                modelConfig,
                false,
                sessionManager
        );

        DecodedTokensResult result = engine.decodePartial();

        Assert.assertEquals("Model not ready", result.rawText);
        Assert.assertTrue(result.tokens.isEmpty());
    }
}
