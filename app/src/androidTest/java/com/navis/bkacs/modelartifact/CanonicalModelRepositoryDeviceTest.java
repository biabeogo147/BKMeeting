package com.navis.bkacs.modelartifact;

import android.content.Context;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.BuildConfig;
import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.catalog.AsrSampleCatalog;
import com.navis.bkacs.asr.model.OnnxSessionManager;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.model.PunctuationOnnxSessionManager;
import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;
import com.navis.bkacs.runtime.DefaultLaneSelector;
import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.QnnRuntimeSurfaceContract;
import com.navis.bkacs.runtime.RuntimeConfig;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;
import com.navis.bkacs.runtime.RuntimeLaneDecision;
import com.navis.bkacs.runtime.RuntimeProvider;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Physical-device checks for canonical model identity and strict HTP loading. */
@RunWith(AndroidJUnit4.class)
public final class CanonicalModelRepositoryDeviceTest {
    private static final String APP_EVIDENCE_TAG = "CANONICAL_APP";
    private static final String ZIPFORMER_COMPILED_CHECKSUM =
            "8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d";
    private static final String VPCD_COMPILED_CHECKSUM =
            "c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4";

    private OnnxSessionManager asrSession;
    private PunctuationOnnxSessionManager punctuationSession;

    /** Closes native sessions after each device assertion. */
    @After
    public void tearDown() {
        if (punctuationSession != null) {
            punctuationSession.close();
        }
        if (asrSession != null) {
            asrSession.close();
        }
    }

    /** Resolves exact retained NPU artifacts and loads both primary sessions on HTP. */
    @Test
    public void qnnSurfaceResolvesCanonicalArtifactsAndLoadsStrictHtp() throws Exception {
        Assume.assumeTrue(
                QnnRuntimeSurfaceContract.usesOfficialAndroidQnn(
                        BuildConfig.RUNTIME_SURFACE,
                        BuildConfig.QNN_RUNTIME_PACKAGED
                )
        );
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ModelArtifactRepository repository = new ModelArtifactRepository(context);
        ResolvedModelArtifact zipformer = repository.resolve(
                "zipformer",
                RuntimeTargetProfile.ARM64_QNN_PACKAGED
        );
        ResolvedModelArtifact vpcd = repository.resolve(
                "vpcd",
                RuntimeTargetProfile.ARM64_QNN_PACKAGED
        );

        Assert.assertEquals(
                ZIPFORMER_COMPILED_CHECKSUM,
                zipformer.manifest.requireComponent("encoder").checksum
        );
        Assert.assertEquals(
                VPCD_COMPILED_CHECKSUM,
                vpcd.manifest.requireComponent("model").checksum
        );
        Assert.assertEquals("qnn-htp", zipformer.manifest.requireComponent("encoder").executionTarget);
        Assert.assertEquals("cpu", zipformer.manifest.requireComponent("decoder").executionTarget);
        Assert.assertEquals("cpu", zipformer.manifest.requireComponent("joiner").executionTarget);
        Assert.assertEquals("qnn-htp", vpcd.manifest.requireComponent("model").executionTarget);
        Assert.assertEquals("cpu", vpcd.manifest.requireComponent("tokenizer_encode").executionTarget);
        Assert.assertEquals("cpu", vpcd.manifest.requireComponent("tokenizer_decode").executionTarget);

        RuntimeConfig strictHtp = new RuntimeConfig(
                ExecutionMode.QNN_HTP_STRICT,
                "htp",
                "balanced",
                false
        );
        AsrConfig.ModelConfig asrModel = new AsrConfig.ModelConfig("zipformer");
        ModelPathResolver.ResolvedModelPaths asrPaths =
                new ModelPathResolver(context, asrModel).resolveModelPaths();
        asrSession = new OnnxSessionManager();
        asrSession.load(asrPaths, new AsrConfig.InferenceConfig(), asrModel, strictHtp);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, asrSession.getDiagnostics().encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, asrSession.getDiagnostics().decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, asrSession.getDiagnostics().joinerProvider);

        PostProcessConfig.ModelConfig punctuationModel =
                new PostProcessConfig.ModelConfig("vpcd");
        PunctuationModelPathResolver.ResolvedModelPaths punctuationPaths =
                new PunctuationModelPathResolver(context, punctuationModel).resolveModelPaths();
        punctuationSession = new PunctuationOnnxSessionManager();
        punctuationSession.load(punctuationPaths, punctuationModel, strictHtp);
        Assert.assertEquals(
                RuntimeProvider.QNN_HTP,
                punctuationSession.getDiagnostics().punctuationModelProvider
        );
        Assert.assertEquals(
                RuntimeProvider.CPU,
                punctuationSession.getDiagnostics().tokenizerProvider
        );
    }

    /** Runs the ten bundled audio samples and emits machine-readable application truth. */
    @Test
    public void applicationSamplesEmitCanonicalRawAndFinalOutputs() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        RuntimeTargetProfile targetProfile = new RuntimeEnvironmentDetector().detect();
        RuntimeLaneDecision lane = DefaultLaneSelector.select(targetProfile);
        ModelArtifactRepository repository = new ModelArtifactRepository(context);
        ResolvedModelArtifact zipformer = repository.resolve("zipformer", targetProfile);
        ResolvedModelArtifact vpcd = repository.resolve("vpcd", targetProfile);
        RecognitionSessionConfig sessionConfig = buildApplicationConfig(context, lane);
        ApplicationSampleCollector collector = new ApplicationSampleCollector();
        SpeechRecognizerEngine engine = AsrEngineFactory.create(context);
        engine.setListener(collector::onEvent);
        try {
            engine.initialize(sessionConfig);
            collector.assertNoError("initialization");
            for (AsrSampleCatalog.SampleOption sample : AsrSampleCatalog.load()) {
                collector.beginSample(sample.sampleId);
                engine.runSample(sample.assetPath);
                ApplicationSampleOutput output = collector.completeSample(sample.sampleId);
                JSONObject evidence = new JSONObject();
                evidence.put("sample_id", sample.sampleId);
                evidence.put("asset_path", sample.assetPath);
                evidence.put("raw_text", output.rawText);
                evidence.put("final_text", output.finalText);
                evidence.put("runtime_target_profile", targetProfile.name());
                evidence.put("execution_mode", lane.runtimeConfig.executionMode.name());
                evidence.put("zipformer_artifact_id", zipformer.descriptor.artifactId);
                evidence.put(
                        "zipformer_primary_checksum",
                        zipformer.manifest.requireComponent("encoder").checksum
                );
                evidence.put("vpcd_artifact_id", vpcd.descriptor.artifactId);
                evidence.put(
                        "vpcd_primary_checksum",
                        vpcd.manifest.requireComponent("model").checksum
                );
                Log.i(APP_EVIDENCE_TAG, "APP_SAMPLE_RESULT " + evidence);
            }
        } finally {
            engine.release();
        }
    }

    private static RecognitionSessionConfig buildApplicationConfig(
            Context context,
            RuntimeLaneDecision lane
    ) {
        RecognitionSessionConfig base = AsrConfigLoader.loadFromAssets(
                context,
                "asr_config.json",
                new RecognitionSessionConfig()
        );
        RuntimeConfig runtime = lane.runtimeConfig;
        return new RecognitionSessionConfig(
                new AsrConfig(
                        base.asr.audio,
                        base.asr.preprocess,
                        base.asr.pipeline,
                        base.asr.vad,
                        base.asr.inference,
                        base.asr.model,
                        runtime
                ),
                new PostProcessConfig(
                        base.postProcess.enabled,
                        base.postProcess.windowTokenCount,
                        base.postProcess.model,
                        runtime,
                        base.postProcess.strategy
                ),
                base.ui
        );
    }

    /** Captures the terminal raw and punctuated output for one application sample. */
    private static final class ApplicationSampleCollector {
        private String activeSampleId = "";
        private String rawText = "";
        private String finalText = "";
        private String error = "";
        private RecognizerState state = RecognizerState.IDLE;

        /** Resets output state before one sample begins. */
        synchronized void beginSample(String sampleId) {
            assertNoError("previous sample");
            activeSampleId = sampleId == null ? "" : sampleId;
            rawText = "";
            finalText = "";
            state = RecognizerState.IDLE;
        }

        /** Applies one recognition event to the currently active sample. */
        synchronized void onEvent(RecognitionEvent event) {
            if (event instanceof RecognitionEvent.RawFinalResult) {
                rawText = ((RecognitionEvent.RawFinalResult) event).getText();
                finalText = rawText;
            } else if (event instanceof RecognitionEvent.FinalResult) {
                finalText = ((RecognitionEvent.FinalResult) event).getText();
            } else if (event instanceof RecognitionEvent.StateChanged) {
                state = ((RecognitionEvent.StateChanged) event).getState();
            } else if (event instanceof RecognitionEvent.Error) {
                RecognitionEvent.Error failure = (RecognitionEvent.Error) event;
                error = failure.getCode() + ": " + failure.getMessage();
            }
        }

        /** Returns a validated terminal sample output after synchronous playback. */
        synchronized ApplicationSampleOutput completeSample(String sampleId) {
            assertNoError(sampleId);
            Assert.assertEquals(activeSampleId, sampleId);
            Assert.assertEquals(RecognizerState.STOPPED, state);
            Assert.assertFalse("Raw output is empty for " + sampleId, rawText.trim().isEmpty());
            Assert.assertFalse("Final output is empty for " + sampleId, finalText.trim().isEmpty());
            return new ApplicationSampleOutput(rawText, finalText);
        }

        /** Fails immediately when model loading or inference emitted an error. */
        synchronized void assertNoError(String stage) {
            Assert.assertTrue(stage + " failed: " + error, error.isEmpty());
        }
    }

    /** Immutable output pair emitted by the main application pipeline. */
    private static final class ApplicationSampleOutput {
        final String rawText;
        final String finalText;

        /** Creates one terminal raw/final output pair. */
        ApplicationSampleOutput(String rawText, String finalText) {
            this.rawText = rawText == null ? "" : rawText;
            this.finalText = finalText == null ? "" : finalText;
        }
    }
}
