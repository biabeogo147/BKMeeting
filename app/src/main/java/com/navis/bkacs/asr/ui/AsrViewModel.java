package com.navis.bkacs.asr.ui;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.api.AsrConfigLoader;
import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.catalog.AsrModelCatalog;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.postprocess.catalog.PunctuationModelCatalog;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AsrViewModel extends AndroidViewModel {
    private static final String SAMPLE_ASSET_PATH = "speech/sample-2.wav";

    private final SpeechRecognizerEngine engine;
    private final ExecutorService engineExecutor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<AsrUiState> uiState = new MutableLiveData<>(new AsrUiState());

    private final RecognitionSessionConfig baseConfig;
    private final List<AsrModelCatalog.ModelOption> asrModelOptions;
    private final List<PunctuationModelCatalog.ModelOption> punctuationModelOptions;

    private AsrModelCatalog.ModelOption selectedAsrModel;
    private PunctuationModelCatalog.ModelOption selectedPunctuationModel;

    public AsrViewModel(@NonNull Application application) {
        super(application);
        this.engine = AsrEngineFactory.create(application);
        this.engine.setListener(this::reduce);
        this.baseConfig = AsrConfigLoader.loadFromAssets(application, "asr_config.json", new RecognitionSessionConfig());
        this.asrModelOptions = AsrModelCatalog.all();
        this.punctuationModelOptions = PunctuationModelCatalog.all();
        this.selectedAsrModel = asrModelOptions.isEmpty() ? null : asrModelOptions.get(0);
        this.selectedPunctuationModel = punctuationModelOptions.isEmpty() ? null : punctuationModelOptions.get(0);
        publishSelectionState(false, false, false, null, null);
        initializeEngine(false);
    }

    public LiveData<AsrUiState> getUiState() {
        return uiState;
    }

    public List<AsrModelCatalog.ModelOption> getAsrModelOptions() {
        return asrModelOptions;
    }

    public List<PunctuationModelCatalog.ModelOption> getPunctuationModelOptions() {
        return punctuationModelOptions;
    }

    public void selectAsrModel(int position) {
        if (position < 0 || position >= asrModelOptions.size()) {
            return;
        }
        AsrModelCatalog.ModelOption next = asrModelOptions.get(position);
        if (selectedAsrModel != null && selectedAsrModel.name.equals(next.name)) {
            return;
        }
        selectedAsrModel = next;
        publishSelectionState(false, true, false, null, null);
        initializeEngine(true);
    }

    public void selectPunctuationModel(int position) {
        if (position < 0 || position >= punctuationModelOptions.size()) {
            return;
        }
        PunctuationModelCatalog.ModelOption next = punctuationModelOptions.get(position);
        if (selectedPunctuationModel != null && selectedPunctuationModel.displayName.equals(next.displayName)) {
            return;
        }
        selectedPunctuationModel = next;
        publishSelectionState(false, false, false, null, "Switched punctuation model: " + next.displayName);
        engineExecutor.execute(() -> engine.updatePostProcessModel(next.config));
    }

    public void startRecognition() {
        engineExecutor.execute(engine::start);
    }

    public void stopRecognition() {
        engineExecutor.execute(engine::stop);
    }

    public void runSampleTest() {
        updateState(current -> new AsrUiState(
                current.state,
                "",
                "",
                current.tokens,
                current.selectedAsrModelName,
                current.selectedPunctuationModelName,
                current.isInitializing,
                current.isSwitchingModel,
                true,
                null,
                null
        ));
        engineExecutor.execute(() -> engine.runSample(SAMPLE_ASSET_PATH));
    }

    public void consumeUserMessage() {
        updateState(current -> new AsrUiState(
                current.state,
                current.realtimeText,
                current.finalText,
                current.tokens,
                current.selectedAsrModelName,
                current.selectedPunctuationModelName,
                current.isInitializing,
                current.isSwitchingModel,
                current.isRunningSampleTest,
                current.lastError,
                null
        ));
    }

    @Override
    protected void onCleared() {
        engine.release();
        engineExecutor.shutdownNow();
        super.onCleared();
    }

    private void initializeEngine(boolean isSwitchingModel) {
        updateState(current -> new AsrUiState(
                current.state,
                current.realtimeText,
                current.finalText,
                current.tokens,
                getSelectedAsrModelName(),
                getSelectedPunctuationModelName(),
                true,
                isSwitchingModel,
                current.isRunningSampleTest,
                null,
                null
        ));
        RecognitionSessionConfig sessionConfig = buildSessionConfig();
        engineExecutor.execute(() -> {
            if (isSwitchingModel) {
                engine.reconfigure(sessionConfig);
            } else {
                engine.initialize(sessionConfig);
            }
            postUserMessage("Active ASR model: " + getSelectedAsrModelName() + " | punc: " + getSelectedPunctuationModelName());
        });
    }

    private RecognitionSessionConfig buildSessionConfig() {
        PostProcessConfig.ModelConfig postModelConfig =
                selectedPunctuationModel != null ? selectedPunctuationModel.config : baseConfig.postProcess.model;

        PostProcessConfig postProcessConfig = new PostProcessConfig(
                baseConfig.postProcess.enabled,
                baseConfig.postProcess.windowTokenCount,
                postModelConfig
        );

        return new RecognitionSessionConfig(
                new AsrConfig(
                        baseConfig.asr.audio,
                        baseConfig.asr.preprocess,
                        baseConfig.asr.pipeline,
                        baseConfig.asr.vad,
                        baseConfig.asr.inference,
                        selectedAsrModel != null ? selectedAsrModel.config : baseConfig.asr.model
                ),
                postProcessConfig
        );
    }

    private void reduce(RecognitionEvent event) {
        AsrUiState current = uiState.getValue() == null ? new AsrUiState() : uiState.getValue();

        if (event instanceof RecognitionEvent.PartialResult) {
            RecognitionEvent.PartialResult partial = (RecognitionEvent.PartialResult) event;
            uiState.postValue(new AsrUiState(
                    current.state,
                    partial.getText(),
                    current.finalText,
                    partial.getTokens(),
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    false,
                    false,
                    current.isRunningSampleTest,
                    null,
                    null
            ));
            return;
        }

        if (event instanceof RecognitionEvent.FinalResult) {
            RecognitionEvent.FinalResult result = (RecognitionEvent.FinalResult) event;
            uiState.postValue(new AsrUiState(
                    current.state,
                    "",
                    result.getText(),
                    result.getTokens(),
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    false,
                    false,
                    false,
                    null,
                    null
            ));
            return;
        }

        if (event instanceof RecognitionEvent.StateChanged) {
            RecognizerState state = ((RecognitionEvent.StateChanged) event).getState();
            uiState.postValue(new AsrUiState(
                    state,
                    current.realtimeText,
                    current.finalText,
                    current.tokens,
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    state == RecognizerState.INITIALIZED ? false : current.isInitializing,
                    state == RecognizerState.INITIALIZED ? false : current.isSwitchingModel,
                    state == RecognizerState.STOPPED ? false : current.isRunningSampleTest,
                    current.lastError,
                    current.userMessage
            ));
            return;
        }

        if (event instanceof RecognitionEvent.Error) {
            RecognitionEvent.Error error = (RecognitionEvent.Error) event;
            String message = error.getCode() + ": " + error.getMessage();
            uiState.postValue(new AsrUiState(
                    current.state,
                    current.realtimeText,
                    current.finalText,
                    current.tokens,
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    false,
                    false,
                    false,
                    message,
                    message
            ));
        }
    }

    private void publishSelectionState(boolean isInitializing, boolean isSwitchingModel, boolean isRunningSampleTest, String lastError, String userMessage) {
        updateState(current -> new AsrUiState(
                current.state,
                current.realtimeText,
                current.finalText,
                current.tokens,
                getSelectedAsrModelName(),
                getSelectedPunctuationModelName(),
                isInitializing,
                isSwitchingModel,
                isRunningSampleTest,
                lastError,
                userMessage
        ));
    }

    private void postUserMessage(String message) {
        updateState(current -> new AsrUiState(
                current.state,
                current.realtimeText,
                current.finalText,
                current.tokens,
                current.selectedAsrModelName,
                current.selectedPunctuationModelName,
                current.isInitializing,
                current.isSwitchingModel,
                current.isRunningSampleTest,
                current.lastError,
                message
        ));
    }

    private void updateState(StateTransformer transformer) {
        AsrUiState current = uiState.getValue() == null ? new AsrUiState() : uiState.getValue();
        uiState.postValue(transformer.transform(current));
    }

    private String getSelectedAsrModelName() {
        return selectedAsrModel == null ? "" : selectedAsrModel.name;
    }

    private String getSelectedPunctuationModelName() {
        return selectedPunctuationModel == null ? "" : selectedPunctuationModel.displayName;
    }

    private interface StateTransformer {
        AsrUiState transform(AsrUiState current);
    }
}
