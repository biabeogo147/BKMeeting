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
import com.navis.bkacs.asr.catalog.AsrSampleCatalog;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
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

            reduce.invoke(viewModel, new RecognitionEvent.FinalResult("Xin chÃ o.", Collections.emptyList()));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState stateAfterPromotion = viewModel.getUiState().getValue();
            Assert.assertNotNull(stateAfterPromotion);
            Assert.assertEquals("Xin chÃ o.", stateAfterPromotion.finalText);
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
            arguments.putString("vpcd.model.displayName", "VPCD-A4-R1-tail12");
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
                            && config.postProcess.strategy.mode == com.navis.bkacs.postprocess.api.PostProcessConfig.StrategyConfig.Mode.TAIL_WINDOW
                            && config.postProcess.strategy.tailWindowTokenCount == 12
            ));

            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("VPCD-A4-R1-tail12", state.selectedPunctuationModelName);
            Assert.assertTrue(state.runtimeLaneSummary.contains("Punc=VPCD-A4-R1-tail12"));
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
    public void runSampleTest_usesSelectedSampleAssetPathAndPublishesSelectedSampleLabel() {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class);
             MockedStatic<AsrSampleCatalog> sampleCatalog = Mockito.mockStatic(AsrSampleCatalog.class)) {
            mockViewModelDependencies(application, engine, engineFactory, configLoader, sampleCatalog);

            AsrViewModel viewModel = new AsrViewModel(application);
            viewModel.selectSample(1);
            viewModel.runSampleTest();

            Mockito.verify(engine, Mockito.timeout(1000L)).runSample("speech/sample-2.wav");
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("sample-2", state.selectedSampleId);
            Assert.assertEquals("S02 - THEO BÀ ĐÂY LÀ MỘT...", state.selectedSampleLabel);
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
        ))
                .thenReturn(defaultSamples());
    }

    private static List<AsrSampleCatalog.SampleOption> defaultSamples() {
        return List.of(
                new AsrSampleCatalog.SampleOption("sample-1", "speech/sample-1.mp3", "S01 - CHÀO CÁC BẠN HÔM NAY..."),
                new AsrSampleCatalog.SampleOption("sample-2", "speech/sample-2.wav", "S02 - THEO BÀ ĐÂY LÀ MỘT...")
        );
    }
    private static boolean readLiveControlsEnabled(AsrUiState state) {
        try {
            Field field = AsrUiState.class.getField("liveControlsEnabled");
            return field.getBoolean(state);
        } catch (Exception exception) {
            throw new AssertionError("AsrUiState should expose liveControlsEnabled", exception);
        }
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
}
