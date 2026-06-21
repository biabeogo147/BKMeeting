package com.navis.bkacs.asr.runtime;

import android.content.Context;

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
public class SampleFlowInstrumentationTest {
    private static final long TIMEOUT_SECONDS = 45L;

    private SpeechRecognizerEngine engine;

    @After
    public void tearDown() {
        if (engine != null) {
            engine.release();
        }
        StreamingPerfTracker.clearLatestSnapshot();
    }

    @Test
    public void runSample_emitsNonEmptyFinalResult_withDefaultConfig() throws Exception {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        RecognitionSessionConfig config = AsrConfigLoader.loadFromAssets(
                appContext,
                "asr_config.json",
                new RecognitionSessionConfig()
        );

        CountDownLatch initialized = new CountDownLatch(1);
        CountDownLatch finalResult = new CountDownLatch(1);
        AtomicReference<String> finalText = new AtomicReference<>("");
        AtomicReference<String> lastError = new AtomicReference<>("");
        List<RecognizerState> states = new CopyOnWriteArrayList<>();

        engine = AsrEngineFactory.create(appContext);
        engine.setListener(event -> {
            if (event instanceof RecognitionEvent.StateChanged) {
                RecognizerState state = ((RecognitionEvent.StateChanged) event).getState();
                states.add(state);
                if (state == RecognizerState.INITIALIZED) {
                    initialized.countDown();
                }
            } else if (event instanceof RecognitionEvent.FinalResult) {
                finalText.set(((RecognitionEvent.FinalResult) event).getText());
                finalResult.countDown();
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
                "sample run did not emit final result; states=" + states + " error=" + lastError.get(),
                finalResult.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );
        Assert.assertTrue("expected no terminal error", lastError.get().trim().isEmpty());
        Assert.assertFalse("final text should not be empty", finalText.get().trim().isEmpty());
        Assert.assertFalse("final text should not expose decode error", finalText.get().startsWith("Decode error:"));
    }

    @Test
    public void runSample_emitsPartialBeforeFinalResult_withDefaultConfig() throws Exception {
        StreamingPerfTracker.clearLatestSnapshot();
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        RecognitionSessionConfig config = AsrConfigLoader.loadFromAssets(
                appContext,
                "asr_config.json",
                new RecognitionSessionConfig()
        );

        CountDownLatch initialized = new CountDownLatch(1);
        CountDownLatch partialResult = new CountDownLatch(1);
        CountDownLatch rawFinalResult = new CountDownLatch(1);
        CountDownLatch finalResult = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        AtomicReference<String> partialText = new AtomicReference<>("");
        AtomicReference<String> rawFinalText = new AtomicReference<>("");
        AtomicReference<String> finalText = new AtomicReference<>("");
        AtomicReference<String> lastError = new AtomicReference<>("");
        List<RecognizerState> states = new CopyOnWriteArrayList<>();
        List<String> eventOrder = new CopyOnWriteArrayList<>();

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
            } else if (event instanceof RecognitionEvent.PartialResult) {
                String text = ((RecognitionEvent.PartialResult) event).getText();
                if (text != null && !text.trim().isEmpty()) {
                    partialText.set(text);
                    eventOrder.add("partial");
                    partialResult.countDown();
                }
            } else if (event instanceof RecognitionEvent.RawFinalResult) {
                String text = ((RecognitionEvent.RawFinalResult) event).getText();
                if (text != null && !text.trim().isEmpty()) {
                    rawFinalText.set(text);
                    eventOrder.add("raw");
                    rawFinalResult.countDown();
                }
            } else if (event instanceof RecognitionEvent.FinalResult) {
                finalText.set(((RecognitionEvent.FinalResult) event).getText());
                eventOrder.add("final");
                finalResult.countDown();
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
                "sample run did not emit partial result; states=" + states + " error=" + lastError.get(),
                partialResult.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );
        Assert.assertTrue(
                "sample run did not emit raw final result after partial; states=" + states + " error=" + lastError.get(),
                rawFinalResult.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );
        Assert.assertTrue(
                "sample run did not emit final result after partial; states=" + states + " error=" + lastError.get(),
                finalResult.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );
        Assert.assertTrue(
                "sample run did not stop cleanly; states=" + states + " error=" + lastError.get(),
                stopped.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );
        Assert.assertTrue("expected no terminal error", lastError.get().trim().isEmpty());
        Assert.assertFalse("partial text should not be empty", partialText.get().trim().isEmpty());
        Assert.assertFalse("raw final text should not be empty", rawFinalText.get().trim().isEmpty());
        Assert.assertFalse("final text should not be empty", finalText.get().trim().isEmpty());
        Assert.assertFalse("raw final should not expose decode error", rawFinalText.get().startsWith("Decode error:"));
        Assert.assertFalse("final text should not expose decode error", finalText.get().startsWith("Decode error:"));
        Assert.assertTrue("expected partial before raw final", eventOrder.indexOf("partial") >= 0 && eventOrder.indexOf("partial") < eventOrder.indexOf("raw"));
        Assert.assertTrue("expected raw final before punctuated final", eventOrder.indexOf("raw") >= 0 && eventOrder.indexOf("raw") < eventOrder.indexOf("final"));

        StreamingPerfSnapshot snapshot = StreamingPerfTracker.getLatestSnapshot();
        Assert.assertNotNull("expected sample perf snapshot", snapshot);
        Assert.assertTrue("expected positive sample duration", snapshot.sampleDurationMs > 0L);
        Assert.assertTrue("expected first partial during sample playback", snapshot.getTtfpMs() >= 0L && snapshot.getTtfpMs() < snapshot.sampleDurationMs);
        Assert.assertTrue("expected raw final to wait until audio completed", snapshot.rawFinalVisibleMs >= snapshot.sampleDurationMs);
    }
}
