package com.navis.bkacs.asr.ui;

import android.app.Application;
import android.os.Bundle;
import android.os.Looper;

import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;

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

import java.lang.reflect.Method;
import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(manifest = Config.NONE, sdk = 34)
public class AsrViewModelTest {

    @Test
    public void reduce_stopAfterFinal_keepsFinalTranscript() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class)) {
            engineFactory.when(() -> AsrEngineFactory.create(application)).thenReturn(engine);
            configLoader.when(() -> AsrConfigLoader.loadFromAssets(
                    Mockito.eq(application),
                    Mockito.eq("asr_config.json"),
                    Mockito.any(RecognitionSessionConfig.class)
            )).thenReturn(new RecognitionSessionConfig());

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
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class)) {
            engineFactory.when(() -> AsrEngineFactory.create(application)).thenReturn(engine);
            configLoader.when(() -> AsrConfigLoader.loadFromAssets(
                    Mockito.eq(application),
                    Mockito.eq("asr_config.json"),
                    Mockito.any(RecognitionSessionConfig.class)
            )).thenReturn(new RecognitionSessionConfig());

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
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class)) {
            engineFactory.when(() -> AsrEngineFactory.create(application)).thenReturn(engine);
            configLoader.when(() -> AsrConfigLoader.loadFromAssets(
                    Mockito.eq(application),
                    Mockito.eq("asr_config.json"),
                    Mockito.any(RecognitionSessionConfig.class)
            )).thenReturn(new RecognitionSessionConfig());

            AsrViewModel viewModel = new AsrViewModel(application);
            Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class);
            reduce.setAccessible(true);

            reduce.invoke(viewModel, new RecognitionEvent.RawFinalResult("xin chao", Collections.emptyList()));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState stateAfterRawFinal = viewModel.getUiState().getValue();
            Assert.assertNotNull(stateAfterRawFinal);
            Assert.assertEquals("xin chao", stateAfterRawFinal.finalText);
            Assert.assertEquals("xin chao", stateAfterRawFinal.rawFinalText);
            Assert.assertTrue(stateAfterRawFinal.isFinalPromotionPending);

            reduce.invoke(viewModel, new RecognitionEvent.FinalResult("Xin chào.", Collections.emptyList()));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState stateAfterPromotion = viewModel.getUiState().getValue();
            Assert.assertNotNull(stateAfterPromotion);
            Assert.assertEquals("Xin chào.", stateAfterPromotion.finalText);
            Assert.assertEquals("xin chao", stateAfterPromotion.rawFinalText);
            Assert.assertFalse(stateAfterPromotion.isFinalPromotionPending);
        }
    }

    @Test
    public void reduce_rawFinalThenStopped_withoutPromotion_clearsPendingState() throws Exception {
        Application application = RuntimeEnvironment.getApplication();
        SpeechRecognizerEngine engine = Mockito.mock(SpeechRecognizerEngine.class);

        try (MockedStatic<AsrEngineFactory> engineFactory = Mockito.mockStatic(AsrEngineFactory.class);
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class)) {
            engineFactory.when(() -> AsrEngineFactory.create(application)).thenReturn(engine);
            configLoader.when(() -> AsrConfigLoader.loadFromAssets(
                    Mockito.eq(application),
                    Mockito.eq("asr_config.json"),
                    Mockito.any(RecognitionSessionConfig.class)
            )).thenReturn(new RecognitionSessionConfig());

            AsrViewModel viewModel = new AsrViewModel(application);
            Method reduce = AsrViewModel.class.getDeclaredMethod("reduce", RecognitionEvent.class);
            reduce.setAccessible(true);

            reduce.invoke(viewModel, new RecognitionEvent.RawFinalResult("xin chao", Collections.emptyList()));
            reduce.invoke(viewModel, new RecognitionEvent.StateChanged(RecognizerState.STOPPED));
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            AsrUiState state = viewModel.getUiState().getValue();
            Assert.assertNotNull(state);
            Assert.assertEquals("xin chao", state.finalText);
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
             MockedStatic<AsrConfigLoader> configLoader = Mockito.mockStatic(AsrConfigLoader.class)) {
            engineFactory.when(() -> AsrEngineFactory.create(application)).thenReturn(engine);
            configLoader.when(() -> AsrConfigLoader.loadFromAssets(
                    Mockito.eq(application),
                    Mockito.eq("asr_config.json"),
                    Mockito.any(RecognitionSessionConfig.class)
            )).thenReturn(new RecognitionSessionConfig());

            AsrViewModel viewModel = new AsrViewModel(application);
            Mockito.clearInvocations(engine);

            Bundle arguments = new Bundle();
            arguments.putString("vpcd.model.displayName", "VPCD-A4-R1-tail12");
            arguments.putString("vpcd.model.name", "tourmii/vietnamese-punc-cap-denorm-v1");
            arguments.putString("vpcd.model.namespace", "models/punctuation/vpcd/qnn_fixed_1024x128");
            arguments.putString("vpcd.model.localSubdir", "models/punctuation/vpcd/qnn_fixed_1024x128");
            arguments.putString("vpcd.model.manifest", "bundle_manifest.json");
            arguments.putString("vpcd.strategy.mode", "TAIL_WINDOW");
            arguments.putString("vpcd.strategy.tail", "12");

            viewModel.applyBenchmarkOverrides(arguments);

            Mockito.verify(engine, Mockito.timeout(1000L)).reconfigure(Mockito.argThat(config ->
                    config != null
                            && config.postProcess != null
                            && config.postProcess.model != null
                            && "models/punctuation/vpcd/qnn_fixed_1024x128".equals(config.postProcess.model.assetsBundleDir)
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
}
