package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.audio.AudioFrame;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import ai.onnxruntime.OrtException;

/**
 * Unit tests for StreamingInferenceEngine.
 */
public class StreamingInferenceEngineJavaTest {

    private OnnxSessionManager sessionManager;
    private AsrConfig.InferenceConfig inferenceConfig;
    private AsrConfig.ModelConfig modelConfig;

    @Before
    public void setUp() {
        sessionManager = new OnnxSessionManager();
        inferenceConfig = new AsrConfig.InferenceConfig(true, 200, 80, 2, 1);
        modelConfig = new AsrConfig.ModelConfig();
    }

    @Test
    public void decodePartial_returnsModelNotReady_whenModelUnavailable() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                null,
                false,
                sessionManager
        );

        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1000L));
        DecodedTokensResult result = engine.decodePartial();

        Assert.assertEquals("", result.rawText);
        Assert.assertTrue(result.tokens.isEmpty());
        Assert.assertEquals("MODEL_NOT_READY", failureCode(result));
    }

    @Test
    public void finalizeSegment_returnsModelNotReady_whenModelUnavailable() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                null,
                false,
                sessionManager
        );

        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1000L));
        DecodedTokensResult result = engine.finalizeSegment();

        Assert.assertEquals("", result.rawText);
        Assert.assertTrue(result.tokens.isEmpty());
        Assert.assertEquals("MODEL_NOT_READY", failureCode(result));
    }

    @Test
    public void acceptAudioChunk_buffersSamples() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                null,
                false,
                sessionManager
        );

        short[] samples = new short[320];
        for (int i = 0; i < 320; i++) {
            samples[i] = (short) (i * 10);
        }

        engine.acceptAudioChunk(new AudioFrame(samples, 16000, 1, 1000L));

        Assert.assertEquals(320, sampleBufferSize(engine));
        Assert.assertEquals(0, featureBufferSize(engine));
    }

    @Test
    public void resetSegment_clearsBuffers() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                null,
                false,
                sessionManager
        );

        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1000L));
        engine.acceptAudioChunk(new AudioFrame(new short[320], 16000, 1, 1020L));

        engine.resetSegment();

        DecodedTokensResult result = engine.decodePartial();
        Assert.assertEquals("", result.rawText);
        Assert.assertEquals("MODEL_NOT_READY", failureCode(result));
    }

    @Test
    public void decodePartial_returnsEmptyWhenNoFeatures() throws OrtException, IOException {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                null,
                false,
                sessionManager
        );

        DecodedTokensResult result = engine.decodePartial();

        Assert.assertEquals("", result.rawText);
        Assert.assertTrue(result.tokens.isEmpty());
        Assert.assertEquals("MODEL_NOT_READY", failureCode(result));
    }

    @Test
    public void acceptAudioChunk_drainsFeatureWindowWithoutLosingRemainder() throws Exception {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                null,
                false,
                sessionManager
        );

        short[] samples = new short[320];
        for (int index = 0; index < 8; index++) {
            engine.acceptAudioChunk(new AudioFrame(samples, 16000, 1, 1_000L + (index * 20L)));
        }

        Assert.assertEquals(0, sampleBufferSize(engine));
        Assert.assertTrue(featureBufferSize(engine) > 0);

        engine.acceptAudioChunk(new AudioFrame(samples, 16000, 1, 1_160L));
        Assert.assertEquals(320, sampleBufferSize(engine));
    }

    @Test
    public void preparePartialDecodeSnapshot_includesResidualSamplesWithoutDrainingBuffer() throws Exception {
        StreamingInferenceEngine engine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                null,
                false,
                sessionManager
        );

        short[] samples = new short[320];
        for (int index = 0; index < 9; index++) {
            engine.acceptAudioChunk(new AudioFrame(samples, 16000, 1, 1_000L + (index * 20L)));
        }

        int extractedFeatureCount = featureBufferSize(engine);
        Assert.assertEquals(320, sampleBufferSize(engine));

        int snapshotFeatureCount = previewSnapshotFeatureCount(engine);
        Assert.assertTrue(
                "partial snapshot should include residual-derived preview frames",
                snapshotFeatureCount > extractedFeatureCount
        );
        Assert.assertEquals("residual preview must not drain live sample buffer", 320, sampleBufferSize(engine));
    }

    private static int sampleBufferSize(StreamingInferenceEngine engine) {
        try {
            Field field = StreamingInferenceEngine.class.getDeclaredField("sampleBuffer");
            field.setAccessible(true);
            Object value = field.get(engine);
            if (value == null) {
                return 0;
            }
            if (value instanceof List) {
                return ((List<?>) value).size();
            }
            Method sizeMethod = value.getClass().getDeclaredMethod("size");
            sizeMethod.setAccessible(true);
            return (Integer) sizeMethod.invoke(value);
        } catch (Exception exception) {
            throw new AssertionError("Unable to inspect sampleBuffer", exception);
        }
    }

    private static int featureBufferSize(StreamingInferenceEngine engine) {
        try {
            Field field = StreamingInferenceEngine.class.getDeclaredField("featureBuffer");
            field.setAccessible(true);
            Object value = field.get(engine);
            return value instanceof List ? ((List<?>) value).size() : 0;
        } catch (Exception exception) {
            throw new AssertionError("Unable to inspect featureBuffer", exception);
        }
    }

    private static int previewSnapshotFeatureCount(StreamingInferenceEngine engine) {
        try {
            Method method = StreamingInferenceEngine.class.getDeclaredMethod("capturePartialPreviewSnapshotLocked");
            method.setAccessible(true);
            Field bufferLockField = StreamingInferenceEngine.class.getDeclaredField("bufferLock");
            bufferLockField.setAccessible(true);
            Object bufferLock = bufferLockField.get(engine);
            Object snapshot;
            synchronized (bufferLock) {
                snapshot = method.invoke(engine);
            }
            Field featureCountField = snapshot.getClass().getDeclaredField("featureCount");
            featureCountField.setAccessible(true);
            return (Integer) featureCountField.get(snapshot);
        } catch (Exception exception) {
            throw new AssertionError("Unable to inspect preview snapshot", exception);
        }
    }

    private static String failureCode(DecodedTokensResult result) {
        try {
            Field field = DecodedTokensResult.class.getField("failureCode");
            Object value = field.get(result);
            return value == null ? "" : value.toString();
        } catch (Exception exception) {
            throw new AssertionError("DecodedTokensResult should expose failureCode", exception);
        }
    }
}
