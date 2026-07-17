package com.navis.bkacs.asr.ui;

import android.app.Application;
import android.os.Bundle;
import android.os.Looper;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.catalog.AsrSampleCatalog;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(manifest = Config.NONE, sdk = 34)
public class AsrViewModelTest {

    @Test
    public void reduce_stopAfterFinal_keepsFinalTranscript() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class);
            reduce.setAccessible(true);

            reduce.invoke(viewModel, new RecognitionEvent.FinalResult("xin chao", Collections.emptyList()));
            reduce.invoke(viewModel, new RecognitionEvent.StateChanged(RecognizerState.STOPPED));

            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals(RecognizerState.STOPPED, state.state);
            Assert.assertEquals("xin chao", state.finalText);
        }
    }

    @Test
    public void reduce_partialThenFinal_clearsRealtimeAndKeepsFinalTranscript() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class);
            reduce.setAccessible(true);

            reduce.invoke(viewModel, new RecognitionEvent.PartialResult("xin", Collections.emptyList()));
            reduce.invoke(viewModel, new RecognitionEvent.FinalResult("xin chao", Collections.emptyList()));
            reduce.invoke(viewModel, new RecognitionEvent.StateChanged(RecognizerState.STOPPED));

            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals(RecognizerState.STOPPED, state.state);
            Assert.assertEquals("", state.realtimeText);
            Assert.assertEquals("xin chao", state.finalText);
            Assert.assertFalse(state.isRunningSampleTest);
        }
    }

    @Test
    public void reduce_rawFinalThenPromotedFinal_updatesPendingStateAndDisplayedFinal() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class);
            reduce.setAccessible(true);

            reduce.invoke(viewModel, new RecognitionEvent.RawFinalResult("xin chao", Collections.emptyList()));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState stateAfterRawFinal = viewModel.getUiState().getValue();
            Assert.assertNotNull(stateAfterRawFinal);
            Assert.assertEquals("", stateAfterRawFinal.finalText);
            Assert.assertEquals("xin chao", stateAfterRawFinal.rawFinalText);
            Assert.assertTrue(stateAfterRawFinal.isFinalPromotionPending);

            reduce.invoke(viewModel, new RecognitionEvent.FinalResult("Xin chao.", Collections.emptyList()));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState stateAfterPromotion = viewModel.getUiState().getValue();
            Assert.assertNotNull(stateAfterPromotion);
            Assert.assertEquals("Xin chao.", stateAfterPromotion.finalText);
            Assert.assertEquals("xin chao", stateAfterPromotion.rawFinalText);
            Assert.assertFalse(stateAfterPromotion.isFinalPromotionPending);
        }
    }

    @Test
    public void reduce_rawFinalThenStopped_withoutPromotion_clearsPendingState() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class);
            reduce.setAccessible(true);

            reduce.invoke(viewModel, new RecognitionEvent.RawFinalResult("xin chao", Collections.emptyList()));
            reduce.invoke(viewModel, new RecognitionEvent.StateChanged(RecognizerState.STOPPED));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("", state.finalText);
            Assert.assertEquals("xin chao", state.rawFinalText);
            Assert.assertFalse(state.isFinalPromotionPending);
            Assert.assertEquals(RecognizerState.STOPPED, state.state);
        }
    }

    @Test
    public void applyBenchmarkOverrides_reconfiguresEngineAndPublishesOverrideDisplayName() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            Mockito.clearInvocations(engine);

            Bundle arguments = new Bundle();
            arguments.putString("vpcd.model.displayName", "VPCD tail-window 12");
            arguments.putString("vpcd.model.name", "tourmii/vietnamese-punc-cap-denorm-v1");
            arguments.putString("vpcd.model.namespace", "models/punctuation/vpcd/precompiled_qnn_onnx");
            arguments.putString("vpcd.model.localSubdir", "models/punctuation/vpcd/precompiled_qnn_onnx");
            arguments.putString("vpcd.model.manifest", "bundle_manifest.json");
            arguments.putString("vpcd.strategy.mode", "TAIL_WINDOW");
            arguments.putString("vpcd.strategy.tail", "12");

            viewModel.applyBenchmarkOverrides(arguments);

            Mockito.verify(engine, Mockito.timeout(1000L)).reconfigure(Mockito.argThat(config ->
                    config != null
                            && config.postProcess != null
                            && config.postProcess.model != null
                            && "models/punctuation/vpcd/precompiled_qnn_onnx".equals(config.postProcess.model.assetsBundleDir)
                            && config.postProcess.strategy != null
                            && config.postProcess.strategy.mode == PostProcessConfig.StrategyConfig.Mode.TAIL_WINDOW
                            && config.postProcess.strategy.tailWindowTokenCount == 12
            ));

            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("VPCD tail-window 12", state.selectedPunctuationModelName);
            Assert.assertTrue(state.runtimeLaneSummary.contains("Punc=VPCD tail-window 12"));
        }
    }

    @Test
    public void state_publishesLiveControlsToggleFromConfig() {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            engineFactory.when(() -> AsrEngineFactory.create(application)).thenReturn(engine);
            configLoader.when(() -> AsrConfigLoader.loadFromAssets(
                    Mockito.eq(application),
                    Mockito.eq("asr_config.json"),
                    Mockito.any(RecognitionSessionConfig.class)
            )).thenReturn(recognitionSessionConfigWithUiEnabled(false));
            sampleCatalog.when(() -> AsrSampleCatalog.load(
                    Mockito.eq(application),
                    Mockito.any(com.navis.bkacs.asr.api.AsrConfig.ModelConfig.class)
            )).thenReturn(defaultSamples());

            AsrViewModel viewModel = new AsrViewModel(application);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertFalse(readLiveControlsEnabled(state));
        }
    }

    @Test
    public void staleEventsFromPreviousGeneration_doNotOverwriteNewSampleState() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            viewModel.runSampleTest();

            invokeReduceForGeneration(
                    viewModel,
                    new RecognitionEvent.RawFinalResult("Decode error: stale result", Collections.emptyList()),
                    0
            );
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("", state.rawFinalText);
            Assert.assertEquals("", state.finalText);
        }
    }

    @Test
    public void runSampleTest_usesSelectedSampleAssetPathAndPublishesSelectedSampleLabel() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            markInitialized(viewModel);
            viewModel.selectSample(1);
            viewModel.runSampleTest();

            Mockito.verify(engine, Mockito.timeout(1000L)).runSample("speech/sample-2.wav");
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("sample-2", state.selectedSampleId);
            Assert.assertEquals("S02 - THEO BA DAY LA MOT...", state.selectedSampleLabel);
        }
    }

    @Test
    public void clearOutputs_clearsTranscriptTokensAndPendingButKeepsSelectionsAndLastError() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            markInitialized(viewModel);
            viewModel.selectSample(1);
            viewModel.selectPunctuationModel(1);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            AsrUiState baseState = viewModel.getUiState().getValue();
            Assert.assertNotNull(baseState);

            pushState(viewModel, new AsrUiState(
                    RecognizerState.STOPPED,
                    "xin",
                    "Xin chao.",
                    "xin chao",
                    List.of(token("xin", 0L, 120L)),
                    "zipformer/fp32",
                    "VPCD (CPU)",
                    baseState.selectedSampleId,
                    baseState.selectedSampleLabel,
                    false,
                    false,
                    false,
                    readLiveControlsEnabled(baseState),
                    baseState.runtimeTargetProfile,
                    baseState.runtimeLaneSummary,
                    "SAMPLE_DECODE_FAILED: boom",
                    true
            ));

            invokeClearOutputs(viewModel);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals(RecognizerState.STOPPED, state.state);
            Assert.assertEquals("", state.realtimeText);
            Assert.assertEquals("", state.finalText);
            Assert.assertEquals("", state.rawFinalText);
            Assert.assertTrue(state.tokens.isEmpty());
            Assert.assertFalse(state.isFinalPromotionPending);
            Assert.assertEquals("SAMPLE_DECODE_FAILED: boom", state.lastError);
            Assert.assertEquals("zipformer/fp32", state.selectedAsrModelName);
            Assert.assertEquals("VPCD FP32 (CPU)", state.selectedPunctuationModelName);
            Assert.assertEquals(baseState.selectedSampleId, state.selectedSampleId);
            Assert.assertEquals(baseState.selectedSampleLabel, state.selectedSampleLabel);
        }
    }

    @Test
    public void clearOutputs_whileSampleRunning_isIgnored() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            AsrUiState baseState = viewModel.getUiState().getValue();
            Assert.assertNotNull(baseState);

            pushState(viewModel, new AsrUiState(
                    RecognizerState.RUNNING,
                    "xin",
                    "",
                    "",
                    List.of(token("xin", 0L, 120L)),
                    baseState.selectedAsrModelName,
                    baseState.selectedPunctuationModelName,
                    baseState.selectedSampleId,
                    baseState.selectedSampleLabel,
                    false,
                    false,
                    true,
                    readLiveControlsEnabled(baseState),
                    baseState.runtimeTargetProfile,
                    baseState.runtimeLaneSummary,
                    null,
                    false
            ));

            invokeClearOutputs(viewModel);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals(RecognizerState.RUNNING, state.state);
            Assert.assertEquals("xin", state.realtimeText);
            Assert.assertEquals("", state.finalText);
            Assert.assertEquals("", state.rawFinalText);
            Assert.assertEquals(1, state.tokens.size());
            Assert.assertTrue(state.isRunningSampleTest);
        }
    }

    @Test
    public void runSampleTest_clearsTokensAndIgnoresDuplicateRequests() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            markInitialized(viewModel);
            viewModel.selectSample(1);
            AsrUiState baseState = viewModel.getUiState().getValue();
            Assert.assertNotNull(baseState);

            pushState(viewModel, new AsrUiState(
                    RecognizerState.STOPPED,
                    "partial",
                    "Final",
                    "raw",
                    List.of(token("stale", 0L, 50L)),
                    baseState.selectedAsrModelName,
                    baseState.selectedPunctuationModelName,
                    "sample-2",
                    "S02 - THEO BA DAY LA MOT...",
                    false,
                    false,
                    false,
                    readLiveControlsEnabled(baseState),
                    baseState.runtimeTargetProfile,
                    baseState.runtimeLaneSummary,
                    null,
                    true
            ));

            viewModel.runSampleTest();
            viewModel.runSampleTest();

            Mockito.verify(engine, Mockito.timeout(1000L).times(1)).runSample("speech/sample-2.wav");
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("", state.realtimeText);
            Assert.assertEquals("", state.finalText);
            Assert.assertEquals("", state.rawFinalText);
            Assert.assertTrue(state.tokens.isEmpty());
            Assert.assertFalse(state.isFinalPromotionPending);
            Assert.assertTrue(state.isRunningSampleTest);
        }
    }

    @Test
    public void clearOutputs_advancesGenerationSoLateEventsDoNotRestoreTranscript() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            markInitialized(viewModel);
            AsrUiState baseState = viewModel.getUiState().getValue();
            Assert.assertNotNull(baseState);
            pushState(viewModel, new AsrUiState(
                    RecognizerState.STOPPED,
                    "partial",
                    "Final",
                    "raw",
                    List.of(token("stale", 0L, 50L)),
                    baseState.selectedAsrModelName,
                    baseState.selectedPunctuationModelName,
                    baseState.selectedSampleId,
                    baseState.selectedSampleLabel,
                    false,
                    false,
                    false,
                    readLiveControlsEnabled(baseState),
                    baseState.runtimeTargetProfile,
                    baseState.runtimeLaneSummary,
                    null,
                    true
            ));
            int staleGeneration = readEventGeneration(viewModel);

            invokeClearOutputs(viewModel);
            invokeReduceForGeneration(
                    viewModel,
                    new RecognitionEvent.PartialResult("stale partial", List.of(token("stale", 0L, 50L))),
                    staleGeneration
            );
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("", state.realtimeText);
            Assert.assertEquals("", state.finalText);
            Assert.assertEquals("", state.rawFinalText);
            Assert.assertTrue(state.tokens.isEmpty());
        }
    }

    @Test
    public void selectPunctuationModel_whileIdle_clearsOutputsAndDropsLateEvents() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            AsrUiState baseState = viewModel.getUiState().getValue();
            Assert.assertNotNull(baseState);

            pushState(viewModel, new AsrUiState(
                    RecognizerState.STOPPED,
                    "partial",
                    "Final",
                    "raw",
                    List.of(token("stale", 0L, 50L)),
                    baseState.selectedAsrModelName,
                    baseState.selectedPunctuationModelName,
                    baseState.selectedSampleId,
                    baseState.selectedSampleLabel,
                    false,
                    false,
                    false,
                    readLiveControlsEnabled(baseState),
                    baseState.runtimeTargetProfile,
                    baseState.runtimeLaneSummary,
                    null,
                    true
            ));
            int staleGeneration = readEventGeneration(viewModel);

            viewModel.selectPunctuationModel(1);
            invokeReduceForGeneration(
                    viewModel,
                    new RecognitionEvent.RawFinalResult("stale raw", List.of(token("stale", 0L, 50L))),
                    staleGeneration
            );
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            Mockito.verify(engine, Mockito.timeout(1000L)).updatePostProcessModel(Mockito.argThat(config ->
                    config != null && "models/punctuation/vpcd/fp32".equals(config.assetsBundleDir)
            ));
            Mockito.verify(engine, Mockito.never()).runSample(Mockito.anyString());

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("", state.realtimeText);
            Assert.assertEquals("", state.finalText);
            Assert.assertEquals("", state.rawFinalText);
            Assert.assertTrue(state.tokens.isEmpty());
            Assert.assertFalse(state.isRunningSampleTest);
            Assert.assertFalse(state.isFinalPromotionPending);
            Assert.assertEquals("VPCD FP32 (CPU)", state.selectedPunctuationModelName);
        }
    }

    @Test
    public void selectAsrModel_onPackagedSurface_clearsOutputsAndDoesNotRunSample() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class);
             MockedConstruction<RuntimeEnvironmentDetector> detectorConstruction = Mockito.mockConstruction(
                     RuntimeEnvironmentDetector.class,
                     (mock, context) -> Mockito.when(mock.detect()).thenReturn(RuntimeTargetProfile.ARM64_QNN_PACKAGED)
             )) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            Mockito.clearInvocations(engine);

            AsrUiState baseState = viewModel.getUiState().getValue();
            Assert.assertNotNull(baseState);

            pushState(viewModel, new AsrUiState(
                    RecognizerState.STOPPED,
                    "partial",
                    "Final",
                    "raw",
                    List.of(token("stale", 0L, 50L)),
                    baseState.selectedAsrModelName,
                    baseState.selectedPunctuationModelName,
                    baseState.selectedSampleId,
                    baseState.selectedSampleLabel,
                    false,
                    false,
                    false,
                    readLiveControlsEnabled(baseState),
                    baseState.runtimeTargetProfile,
                    baseState.runtimeLaneSummary,
                    null,
                    true
            ));

            viewModel.selectAsrModel(0);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            Mockito.verify(engine, Mockito.timeout(1000L)).reconfigure(Mockito.argThat(config ->
                    config != null
                            && config.asr != null
                            && config.asr.model != null
                            && "models/asr/zipformer/fp32".equals(config.asr.model.assetsBundleDir)
            ));
            Mockito.verify(engine, Mockito.never()).runSample(Mockito.anyString());

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("", state.realtimeText);
            Assert.assertEquals("", state.finalText);
            Assert.assertEquals("", state.rawFinalText);
            Assert.assertTrue(state.tokens.isEmpty());
            Assert.assertEquals("zipformer/fp32", state.selectedAsrModelName);
        }
    }

    private static void mockViewModelDependencies(
            Application application,
            SpeechRecognizerEngine engine,
            MockedStatic<AsrEngineFactory> engineFactory,
            MockedStatic<AsrConfigLoader> configLoader,
            MockedStatic<AsrSampleCatalog> sampleCatalog
    ) {
        engineFactory.when(() -> AsrEngineFactory.create(application)).thenReturn(engine);
        configLoader.when(() -> AsrConfigLoader.loadFromAssets(
                Mockito.eq(application),
                Mockito.eq("asr_config.json"),
                Mockito.any(RecognitionSessionConfig.class)
        )).thenReturn(new RecognitionSessionConfig());
        sampleCatalog.when(() -> AsrSampleCatalog.load(
                Mockito.eq(application),
                Mockito.any(com.navis.bkacs.asr.api.AsrConfig.ModelConfig.class)
        )).thenReturn(defaultSamples());
    }

    private static List<AsrSampleCatalog.SampleOption> defaultSamples() {
        return List.of(
                new AsrSampleCatalog.SampleOption("sample-1", "speech/sample-1.mp3", "S01 - CHAO CAC BAN HOM NAY..."),
                new AsrSampleCatalog.SampleOption("sample-2", "speech/sample-2.wav", "S02 - THEO BA DAY LA MOT...")
        );
    }

    private static TokenTimestamp token(String token, long startMs, long endMs) {
        return new TokenTimestamp(token, startMs, endMs);
    }

    private static boolean readLiveControlsEnabled(AsrUiState state) {
        try {
            Field field = AsrUiState.class.getField("liveControlsEnabled");
            return field.getBoolean(state);
        } catch (Exception exception) {
            throw new AssertionError("AsrUiState should expose liveControlsEnabled", exception);
        }
    }

    private static int readEventGeneration(AsrViewModel viewModel) {
        try {
            Field field = AsrViewModel.class.getDeclaredField("activeEventGeneration");
            field.setAccessible(true);
            AtomicInteger generation = (AtomicInteger) field.get(viewModel);
            return generation.get();
        } catch (Exception exception) {
            throw new AssertionError("AsrViewModel should track activeEventGeneration", exception);
        }
    }

    private static void invokeClearOutputs(AsrViewModel viewModel) throws Exception {
        Method clearOutputs = AsrViewModel.class.getDeclaredMethod("clearOutputs");
        clearOutputs.setAccessible(true);
        clearOutputs.invoke(viewModel);
    }

    private static void pushState(AsrViewModel viewModel, AsrUiState state) throws Exception {
        Method postUiState = AsrViewModel.class.getDeclaredMethod("postUiState", AsrUiState.class);
        postUiState.setAccessible(true);
        postUiState.invoke(viewModel, state);
    }

    private static RecognitionSessionConfig recognitionSessionConfigWithUiEnabled(boolean enabled) {
        try {
            Class<?> uiClass = Class.forName("com.navis.bkacs.asr.api.RecognitionSessionConfig$UiConfig");
            Constructor<?> uiConstructor = uiClass.getConstructor(boolean.class);
            Object uiConfig = uiConstructor.newInstance(enabled);
            Constructor<RecognitionSessionConfig> sessionConstructor =
                    RecognitionSessionConfig.class.getConstructor(AsrConfig.class, PostProcessConfig.class, uiClass);
            return sessionConstructor.newInstance(new AsrConfig(), new PostProcessConfig(), uiConfig);
        } catch (Exception exception) {
            throw new AssertionError("RecognitionSessionConfig should support UiConfig construction", exception);
        }
    }

    private static void invokeReduceForGeneration(
            AsrViewModel viewModel,
            RecognitionEvent event,
            int generation
    ) throws Exception {
        Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class, int.class);
        reduce.setAccessible(true);
        reduce.invoke(viewModel, event, generation);
    }

    private static void markInitialized(AsrViewModel viewModel) throws Exception {
        Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class);
        reduce.setAccessible(true);
        reduce.invoke(viewModel, new RecognitionEvent.StateChanged(RecognizerState.INITIALIZED));
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
}
