package com.navis.bkacs.asr.runtime;

import android.content.Context;
import android.os.Bundle;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.perf.StreamingPerfSnapshot;
import com.navis.bkacs.asr.perf.StreamingPerfTracker;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.runtime.BenchmarkConfigOverrides;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class RealtimePerfInstrumentationTest {
    private static final long TIMEOUT_SECONDS = 30L;

    private SpeechRecognizerEngine engine;

    @After
    public void tearDown() {
        if (engine != null) {
            engine.release();
        }
        StreamingPerfTracker.clearLatestSnapshot();
    }

    @Test
    public void runSample_publishesPerfSnapshot() throws Exception {
        StreamingPerfTracker.clearLatestSnapshot();

        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Bundle arguments = InstrumentationRegistry.getArguments();
        RecognitionSessionConfig config = AsrConfigLoader.loadFromAssets(
                appContext,
                "asr_config.json",
                new RecognitionSessionConfig()
        );
        PostProcessConfig postProcessConfig = new PostProcessConfig(
                config.postProcess.enabled,
                config.postProcess.windowTokenCount,
                BenchmarkConfigOverrides.readModelConfig(arguments, config.postProcess.model),
                config.postProcess.runtime,
                BenchmarkConfigOverrides.readStrategyConfig(arguments, config.postProcess.strategy)
        );
        config = new RecognitionSessionConfig(config.asr, postProcessConfig);

        CountDownLatch initialized = new CountDownLatch(1);
        CountDownLatch finalTextReady = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        AtomicReference<String> lastError = new AtomicReference<>("");
        List<RecognizerState> states = new CopyOnWriteArrayList<>();

        engine = AsrEngineFactory.create(appContext);
        engine.setListener(event -> {
            if (event instanceof RecognitionEvent.StateChanged) {
                RecognizerState state = ((RecognitionEvent.StateChanged) event).getState();
                states.add(state);
                if (state == RecognizerState.INITIALIZED) {
                    initialized.countDown();
                } else if (state == RecognizerState.STOPPED) {
                    stopped.countDown();
                }
            } else if (event instanceof RecognitionEvent.RawFinalResult) {
                finalTextReady.countDown();
            } else if (event instanceof RecognitionEvent.FinalResult) {
                finalTextReady.countDown();
            } else if (event instanceof RecognitionEvent.Error) {
                RecognitionEvent.Error error = (RecognitionEvent.Error) event;
                lastError.set(error.getCode() + ": " + error.getMessage());
            }
        });

        engine.initialize(config);

        Assert.assertTrue(
                "engine did not initialize; states=" + states + " error=" + lastError.get(),
                initialized.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );

        engine.runSample("speech/sample-1.mp3");

        Assert.assertTrue(
                "sample run did not publish final text; states=" + states + " error=" + lastError.get(),
                finalTextReady.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );
        Assert.assertTrue(
                "sample run did not stop cleanly; states=" + states + " error=" + lastError.get(),
                stopped.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );

        StreamingPerfSnapshot snapshot = StreamingPerfTracker.getLatestSnapshot();
        Assert.assertNotNull("expected latest perf snapshot to be published", snapshot);
        Assert.assertTrue("meaningfulPartialCount should be > 0", snapshot.meaningfulPartialCount > 0);
        Assert.assertFalse("partialEventOffsetsMs should not be empty", snapshot.partialEventOffsetsMs.isEmpty());
        Assert.assertTrue("ttfpMs should be >= 0", snapshot.getTtfpMs() >= 0L);
        Assert.assertTrue("finalMs should be >= ttfpMs", snapshot.getFinalMs() >= snapshot.getTtfpMs());
        Assert.assertTrue("cumulativeDecodeSteps should be >= 0", snapshot.cumulativeDecodeSteps >= 0L);
        Assert.assertTrue("firstPartialTotalMs should be > 0", snapshot.firstPartialTotalMs > 0L);
        Assert.assertTrue("firstPartialDecodeSteps should be >= 0", snapshot.firstPartialDecodeSteps >= 0L);
        Assert.assertTrue("firstPartialDecoderSessionRuns should be >= 0", snapshot.firstPartialDecoderSessionRuns >= 0);
        Assert.assertTrue("firstPartialJoinerSessionRuns should be >= 0", snapshot.firstPartialJoinerSessionRuns >= 0);
        Assert.assertTrue("partialResumeCount should be > 0", snapshot.partialResumeCount > 0);
        Assert.assertEquals("partialFullDecodeFallbackCount should stay at 0", 0, snapshot.partialFullDecodeFallbackCount);
        Assert.assertTrue("partialDecodeBacklogMax should be >= 0", snapshot.partialDecodeBacklogMax >= 0);
        Assert.assertTrue("partialDecodeCoalescedCount should be >= 0", snapshot.partialDecodeCoalescedCount >= 0);
        Assert.assertTrue("audioChunkCopyMsTotal should be >= 0", snapshot.audioChunkCopyMsTotal >= 0.0d);
        Assert.assertTrue("featureExtractMsTotal should be >= 0", snapshot.featureExtractMsTotal >= 0.0d);
        Assert.assertTrue("featureExtractCallCount should be > 0", snapshot.featureExtractCallCount > 0);
        Assert.assertTrue("rawFinalVisibleMs should be > 0", snapshot.rawFinalVisibleMs > 0L);
        Assert.assertTrue("rawFinalTotalMs should be > 0", snapshot.rawFinalTotalMs > 0L);
        Assert.assertTrue("punctuationStartedMs should be >= rawFinalVisibleMs", snapshot.punctuationStartedMs >= snapshot.rawFinalVisibleMs);
        Assert.assertTrue("punctuatedFinalVisibleMs should be >= rawFinalVisibleMs", snapshot.punctuatedFinalVisibleMs >= snapshot.rawFinalVisibleMs);
        Assert.assertTrue(
                "expected at least one final promotion outcome",
                snapshot.finalPromotionChangedTextCount + snapshot.finalPromotionNoopCount > 0
        );
        Assert.assertEquals("droppedFrameCount should stay at 0 for sample harness", 0, snapshot.droppedFrameCount);
    }
}
