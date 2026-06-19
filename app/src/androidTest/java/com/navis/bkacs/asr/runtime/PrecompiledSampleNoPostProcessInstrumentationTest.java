package com.navis.bkacs.asr.runtime;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.catalog.AsrModelCatalog;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.catalog.PunctuationModelCatalog;
import com.navis.bkacs.runtime.DefaultLaneSelector;
import com.navis.bkacs.runtime.QnnInstrumentationTestSupport;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;
import com.navis.bkacs.runtime.RuntimeLaneDecision;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class PrecompiledSampleNoPostProcessInstrumentationTest {
    private static final long INITIALIZE_TIMEOUT_SECONDS = 30L;
    private static final long FINAL_TIMEOUT_SECONDS = 120L;

    private SpeechRecognizerEngine engine;

    @After
    public void tearDown() {
        if (engine != null) {
            engine.release();
        }
    }

    @Test
    public void runSample_emitsFinalResult_whenPostProcessDisabled() throws Exception {
        Assume.assumeTrue(
                "Requires qnnOfficialArm64 surface with official QNN runtime packaging.",
                QnnInstrumentationTestSupport.isOfficialQnnPackagedSurface()
        );

        Assume.assumeTrue(
                "Set qnn.htp.required=true to run precompiled smoke validation on a Snapdragon device.",
                QnnInstrumentationTestSupport.requireQnnHtp()
        );

        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        RecognitionSessionConfig baseConfig = AsrConfigLoader.loadFromAssets(
                appContext,
                "asr_config.json",
                new RecognitionSessionConfig()
        );
        RuntimeTargetProfile profile = new RuntimeEnvironmentDetector().detect();
        RuntimeLaneDecision laneDecision = DefaultLaneSelector.select(profile);

        AsrConfig.ModelConfig asrModel = AsrModelCatalog.require("zipformer/precompiled_qnn_onnx").config;
        List<PunctuationModelCatalog.ModelOption> punctuationOptions =
                PunctuationModelCatalog.forTarget(profile);
        PostProcessConfig.ModelConfig punctuationModel = punctuationOptions.isEmpty()
                ? baseConfig.postProcess.model
                : punctuationOptions.get(0).config;

        RecognitionSessionConfig config = new RecognitionSessionConfig(
                new AsrConfig(
                        baseConfig.asr.audio,
                        baseConfig.asr.preprocess,
                        baseConfig.asr.pipeline,
                        baseConfig.asr.vad,
                        baseConfig.asr.inference,
                        asrModel,
                        laneDecision.runtimeConfig
                ),
                new PostProcessConfig(
                        false,
                        baseConfig.postProcess.windowTokenCount,
                        punctuationModel,
                        laneDecision.runtimeConfig
                )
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
                initialized.await(INITIALIZE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );

        engine.runSample("speech/sample-1.mp3");

        Assert.assertTrue(
                "sample run did not emit final result with post-process disabled; states=" + states + " error=" + lastError.get(),
                finalResult.await(FINAL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        );
        Assert.assertFalse("final text should not be empty", finalText.get().trim().isEmpty());
    }
}
