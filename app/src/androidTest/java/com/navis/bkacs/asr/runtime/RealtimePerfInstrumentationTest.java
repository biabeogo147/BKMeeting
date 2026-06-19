package com.navis.bkacs.asr.runtime;

import android.content.Context;
import android.os.Bundle;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.catalog.AsrModelCatalog;
import com.navis.bkacs.asr.perf.StreamingPerfSnapshot;
import com.navis.bkacs.asr.perf.StreamingPerfTracker;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.runtime.BenchmarkConfigOverrides;
import com.navis.bkacs.runtime.DefaultLaneSelector;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;
import com.navis.bkacs.runtime.RuntimeLaneDecision;
import com.navis.bkacs.runtime.RuntimeTargetProfile;
import com.navis.bkacs.postprocess.catalog.PunctuationModelCatalog;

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
    private static final long TIMEOUT_SECONDS = 120L;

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
        RecognitionSessionConfig baseConfig = AsrConfigLoader.loadFromAssets(
                appContext,
                "asr_config.json",
                new RecognitionSessionConfig()
        );
        RuntimeTargetProfile runtimeTargetProfile = new RuntimeEnvironmentDetector().detect();
        RuntimeLaneDecision laneDecision = DefaultLaneSelector.select(runtimeTargetProfile);
        AsrConfig.ModelConfig asrModelConfig = AsrModelCatalog.require(laneDecision.asrModelName).config;
        PostProcessConfig.ModelConfig defaultPostProcessModel =
                PunctuationModelCatalog.requireNamespace(laneDecision.punctuationNamespace).config;
        PostProcessConfig postProcessConfig = new PostProcessConfig(
                baseConfig.postProcess.enabled,
                baseConfig.postProcess.windowTokenCount,
                BenchmarkConfigOverrides.readModelConfig(arguments, defaultPostProcessModel),
                laneDecision.runtimeConfig,
                BenchmarkConfigOverrides.readStrategyConfig(arguments, baseConfig.postProcess.strategy)
        );
        RecognitionSessionConfig config = new RecognitionSessionConfig(
                new AsrConfig(
                        baseConfig.asr.audio,
                        baseConfig.asr.preprocess,
                        baseConfig.asr.pipeline,
                        baseConfig.asr.vad,
                        baseConfig.asr.inference,
                        asrModelConfig,
                        laneDecision.runtimeConfig
                ),
                postProcessConfig
        );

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
        Assert.assertTrue("firstPartialTotalMs should be >= 0", snapshot.firstPartialTotalMs >= 0L);
        Assert.assertTrue("firstPartialDecodeSteps should be >= 0", snapshot.firstPartialDecodeSteps >= 0L);
        Assert.assertTrue("firstPartialDecoderSessionRuns should be >= 0", snapshot.firstPartialDecoderSessionRuns >= 0);
        Assert.assertTrue("firstPartialJoinerSessionRuns should be >= 0", snapshot.firstPartialJoinerSessionRuns >= 0);
        Assert.assertTrue("partialResumeCount should be > 0", snapshot.partialResumeCount > 0);
        Assert.assertTrue(
                "partialFullDecodeFallbackCount should be non-negative",
                snapshot.partialFullDecodeFallbackCount >= 0
        );
        Assert.assertTrue("partialDecodeBacklogMax should be >= 0", snapshot.partialDecodeBacklogMax >= 0);
        Assert.assertTrue("partialDecodeCoalescedCount should be >= 0", snapshot.partialDecodeCoalescedCount >= 0);
        Assert.assertTrue("audioChunkCopyMsTotal should be >= 0", snapshot.audioChunkCopyMsTotal >= 0.0d);
        Assert.assertTrue("featureExtractMsTotal should be >= 0", snapshot.featureExtractMsTotal >= 0.0d);
        Assert.assertTrue("featureExtractCallCount should be > 0", snapshot.featureExtractCallCount > 0);
        Assert.assertTrue("sampleDurationMs should be > 0", snapshot.sampleDurationMs > 0L);
        Assert.assertTrue("rawFinalVisibleMs should be > 0", snapshot.rawFinalVisibleMs > 0L);
        Assert.assertTrue("rawFinalTotalMs should be > 0", snapshot.rawFinalTotalMs > 0L);
        Assert.assertTrue("raw final should not appear before audio is done", snapshot.rawFinalVisibleMs >= snapshot.sampleDurationMs);
        Assert.assertTrue("raw final lag after audio should be >= 0", snapshot.rawFinalLagAfterAudioMs >= 0L);
        Assert.assertTrue("punctuationStartedMs should be >= rawFinalVisibleMs", snapshot.punctuationStartedMs >= snapshot.rawFinalVisibleMs);
        if (snapshot.punctuatedFinalVisibleMs >= 0L) {
            Assert.assertTrue("punctuatedFinalVisibleMs should be >= rawFinalVisibleMs", snapshot.punctuatedFinalVisibleMs >= snapshot.rawFinalVisibleMs);
            Assert.assertTrue("punctuated final lag after audio should be >= 0", snapshot.punctuatedFinalLagAfterAudioMs >= 0L);
        }
        Assert.assertTrue(
                "expected at least one final promotion outcome",
                snapshot.finalPromotionChangedTextCount + snapshot.finalPromotionNoopCount > 0
        );
        Assert.assertEquals("droppedFrameCount should stay at 0 for sample harness", 0, snapshot.droppedFrameCount);
    }
}
