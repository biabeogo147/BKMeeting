package com.navis.bkacs.asr.ui;

import android.app.Application;
import android.util.Log;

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
import com.navis.bkacs.asr.catalog.AsrSampleCatalog;
import com.navis.bkacs.asr.pipeline.AsrEngineFactory;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.runtime.DefaultLaneSelector;
import com.navis.bkacs.runtime.RuntimeLaneDecision;
import com.navis.bkacs.runtime.RuntimeTargetProfile;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

public class AsrViewModel extends AndroidViewModel {
    private static final String TAG = "AsrViewModel";
    private final SpeechRecognizerEngine engine;
    private final ExecutorService engineExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService eventExecutor = Executors.newSingleThreadExecutor();
    private final Object stateLock = new Object();
    private final AtomicInteger activeEventGeneration = new AtomicInteger(0);
    private final MutableLiveData<AsrUiState> uiState = new MutableLiveData<>(new AsrUiState());
    private final MutableLiveData<AsrUiEffect> uiEffect = new MutableLiveData<>();
    private AsrUiState currentState = new AsrUiState();

    private final RecognitionSessionConfig baseConfig;
    private final RuntimeTargetProfile runtimeTargetProfile;
    private final RuntimeLaneDecision defaultLaneDecision;
    private List<AsrSampleCatalog.SampleOption> sampleOptions;

    private AsrSampleCatalog.SampleOption selectedSample;

    public AsrViewModel(@NonNull Application application) {
        super(application);
        this.engine = AsrEngineFactory.create(application);
        this.engine.setListener(event -> {
            final int eventGenerationAtEmit = activeEventGeneration.get();
            try {
                eventExecutor.execute(() -> reduce(event, eventGenerationAtEmit));
            } catch (RejectedExecutionException ignored) {
                // Ignore late events emitted while the ViewModel is shutting down.
            }
        });
        this.baseConfig = AsrConfigLoader.loadFromAssets(application, "asr_config.json", new RecognitionSessionConfig());
        this.runtimeTargetProfile = new RuntimeEnvironmentDetector().detect();
        this.defaultLaneDecision = DefaultLaneSelector.select(runtimeTargetProfile);
        this.sampleOptions = loadSampleOptions();
        this.selectedSample = resolveSelectedSample(null);
        publishSelectionState(false, false, false, null);
        initializeEngine(false);
    }

    public LiveData<AsrUiState> getUiState() {
        return uiState;
    }

    public LiveData<AsrUiEffect> getUiEffect() {
        return uiEffect;
    }

    public List<AsrSampleCatalog.SampleOption> getSampleOptions() {
        return sampleOptions;
    }

    public void selectSample(int position) {
        if (isInteractionLocked(snapshotState())) {
            return;
        }
        if (position < 0 || sampleOptions == null || position >= sampleOptions.size()) {
            return;
        }
        AsrSampleCatalog.SampleOption next = sampleOptions.get(position);
        if (selectedSample != null && selectedSample.sampleId.equals(next.sampleId)) {
            return;
        }
        selectedSample = next;
        publishSelectionState(false, false, false, null);
    }

    public void startRecognition() {
        advanceEventGeneration();
        engineExecutor.execute(engine::start);
    }

    public void stopRecognition() {
        engineExecutor.execute(engine::stop);
    }

    public void runSampleTest() {
        AsrUiState current = snapshotState();
        if (isInteractionLocked(current)) {
            return;
        }
        advanceEventGeneration();
        postUiState(clearedOutputState(current, false, false, true, null));
        engineExecutor.execute(() -> engine.runSample(getSelectedSampleAssetPath()));
    }

    public void clearOutputs() {
        AsrUiState current = snapshotState();
        if (isInteractionLocked(current)) {
            return;
        }
        advanceEventGeneration();
        postUiState(clearedOutputState(current, current.isInitializing, current.isSwitchingModel, false, current.lastError));
    }

    public void consumeUiEffect() {
        uiEffect.postValue(null);
    }

    @Override
    protected void onCleared() {
        engine.release();
        engineExecutor.shutdownNow();
        eventExecutor.shutdownNow();
        super.onCleared();
    }

    private void initializeEngine(boolean isSwitchingModel) {
        advanceEventGeneration();
        updateState(current -> new AsrUiState(
                current.state,
                isSwitchingModel ? "" : current.realtimeText,
                isSwitchingModel ? "" : current.finalText,
                isSwitchingModel ? "" : current.rawFinalText,
                isSwitchingModel ? Collections.emptyList() : current.tokens,
                getSelectedAsrModelName(),
                getSelectedPunctuationModelName(),
                getSelectedSampleId(),
                getSelectedSampleLabel(),
                true,
                isSwitchingModel,
                false,
                areLiveControlsEnabled(),
                current.runtimeTargetProfile,
                buildLaneSummary(),
                current.lastError,
                isSwitchingModel ? false : current.isFinalPromotionPending
        ));
        RecognitionSessionConfig sessionConfig = buildSessionConfig();
        Log.i(
                TAG,
                "UI_LANE profile=" + runtimeTargetProfile.label
                        + " lane=" + buildLaneSummary()
                        + " sample=" + getSelectedSampleId()
        );
        engineExecutor.execute(() -> {
            if (isSwitchingModel) {
                engine.reconfigure(sessionConfig);
            } else {
                engine.initialize(sessionConfig);
            }
            emitEffect("Active ASR model: " + getSelectedAsrModelName() + " | punc: " + getSelectedPunctuationModelName());
        });
    }

    private RecognitionSessionConfig buildSessionConfig() {
        PostProcessConfig postProcessConfig = new PostProcessConfig(
                baseConfig.postProcess.enabled,
                baseConfig.postProcess.windowTokenCount,
                baseConfig.postProcess.model,
                defaultLaneDecision.runtimeConfig,
                baseConfig.postProcess.strategy
        );

        return new RecognitionSessionConfig(
                new AsrConfig(
                        baseConfig.asr.audio,
                        baseConfig.asr.preprocess,
                        baseConfig.asr.pipeline,
                        baseConfig.asr.vad,
                        baseConfig.asr.inference,
                        baseConfig.asr.model,
                        defaultLaneDecision.runtimeConfig
                ),
                postProcessConfig,
                baseConfig.ui
        );
    }

    private void reduce(RecognitionEvent event) {
        reduce(event, activeEventGeneration.get());
    }

    private void reduce(RecognitionEvent event, int eventGenerationAtEmit) {
        if (eventGenerationAtEmit != activeEventGeneration.get()) {
            return;
        }
        AsrUiState current = snapshotState();

        if (event instanceof RecognitionEvent.PartialResult) {
            RecognitionEvent.PartialResult partial = (RecognitionEvent.PartialResult) event;
            postUiState(new AsrUiState(
                    current.state,
                    partial.getText(),
                    current.finalText,
                    current.rawFinalText,
                    partial.getTokens(),
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    current.selectedSampleId,
                    current.selectedSampleLabel,
                    false,
                    false,
                    current.isRunningSampleTest,
                    current.liveControlsEnabled,
                    current.runtimeTargetProfile,
                    current.runtimeLaneSummary,
                    null,
                    current.isFinalPromotionPending
            ));
            return;
        }

        if (event instanceof RecognitionEvent.RawFinalResult) {
            RecognitionEvent.RawFinalResult result = (RecognitionEvent.RawFinalResult) event;
            postUiState(new AsrUiState(
                    current.state,
                    "",
                    current.finalText,
                    result.getText(),
                    result.getTokens(),
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    current.selectedSampleId,
                    current.selectedSampleLabel,
                    false,
                    false,
                    current.isRunningSampleTest,
                    current.liveControlsEnabled,
                    current.runtimeTargetProfile,
                    current.runtimeLaneSummary,
                    null,
                    true
            ));
            return;
        }

        if (event instanceof RecognitionEvent.FinalResult) {
            RecognitionEvent.FinalResult result = (RecognitionEvent.FinalResult) event;
            postUiState(new AsrUiState(
                    current.state,
                    "",
                    result.getText(),
                    current.rawFinalText,
                    result.getTokens(),
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    current.selectedSampleId,
                    current.selectedSampleLabel,
                    false,
                    false,
                    false,
                    current.liveControlsEnabled,
                    current.runtimeTargetProfile,
                    current.runtimeLaneSummary,
                    null,
                    false
            ));
            return;
        }

        if (event instanceof RecognitionEvent.StateChanged) {
            RecognizerState state = ((RecognitionEvent.StateChanged) event).getState();
            postUiState(new AsrUiState(
                    state,
                    current.realtimeText,
                    current.finalText,
                    current.rawFinalText,
                    current.tokens,
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    current.selectedSampleId,
                    current.selectedSampleLabel,
                    state == RecognizerState.INITIALIZED ? false : current.isInitializing,
                    state == RecognizerState.INITIALIZED ? false : current.isSwitchingModel,
                    state == RecognizerState.STOPPED ? false : current.isRunningSampleTest,
                    current.liveControlsEnabled,
                    current.runtimeTargetProfile,
                    current.runtimeLaneSummary,
                    current.lastError,
                    state == RecognizerState.STOPPED ? false : current.isFinalPromotionPending
            ));
            return;
        }

        if (event instanceof RecognitionEvent.Error) {
            RecognitionEvent.Error error = (RecognitionEvent.Error) event;
            String message = error.getCode() + ": " + error.getMessage();
            postUiState(new AsrUiState(
                    current.state,
                    current.realtimeText,
                    current.finalText,
                    current.rawFinalText,
                    current.tokens,
                    current.selectedAsrModelName,
                    current.selectedPunctuationModelName,
                    current.selectedSampleId,
                    current.selectedSampleLabel,
                    false,
                    false,
                    false,
                    current.liveControlsEnabled,
                    current.runtimeTargetProfile,
                    current.runtimeLaneSummary,
                    message,
                    false
            ));
            emitEffect(message);
        }
    }

    private void publishSelectionState(boolean isInitializing, boolean isSwitchingModel, boolean isRunningSampleTest, String lastError) {
        updateState(current -> new AsrUiState(
                current.state,
                current.realtimeText,
                current.finalText,
                current.rawFinalText,
                current.tokens,
                getSelectedAsrModelName(),
                getSelectedPunctuationModelName(),
                getSelectedSampleId(),
                getSelectedSampleLabel(),
                isInitializing,
                isSwitchingModel,
                isRunningSampleTest,
                areLiveControlsEnabled(),
                runtimeTargetProfile.label,
                buildLaneSummary(),
                lastError,
                current.isFinalPromotionPending
        ));
    }

    private void emitEffect(String message) {
        uiEffect.postValue(new AsrUiEffect(message));
    }

    private void updateState(StateTransformer transformer) {
        postUiState(transformer.transform(snapshotState()));
    }

    private AsrUiState snapshotState() {
        synchronized (stateLock) {
            return currentState == null ? new AsrUiState() : currentState;
        }
    }

    private void postUiState(AsrUiState nextState) {
        synchronized (stateLock) {
            currentState = nextState == null ? new AsrUiState() : nextState;
        }
        uiState.postValue(currentState);
    }

    private AsrUiState clearedOutputState(
            AsrUiState current,
            boolean isInitializing,
            boolean isSwitchingModel,
            boolean isRunningSampleTest,
            String lastError
    ) {
        AsrUiState base = current == null ? new AsrUiState() : current;
        return new AsrUiState(
                base.state,
                "",
                "",
                "",
                Collections.emptyList(),
                getSelectedAsrModelName(),
                getSelectedPunctuationModelName(),
                getSelectedSampleId(),
                getSelectedSampleLabel(),
                isInitializing,
                isSwitchingModel,
                isRunningSampleTest,
                areLiveControlsEnabled(),
                base.runtimeTargetProfile,
                buildLaneSummary(),
                lastError,
                false
        );
    }

    private String getSelectedAsrModelName() {
        return baseConfig == null
                || baseConfig.asr == null
                || baseConfig.asr.model == null
                ? "zipformer"
                : baseConfig.asr.model.modelFamily;
    }

    private String getSelectedPunctuationModelName() {
        return baseConfig == null
                || baseConfig.postProcess == null
                || baseConfig.postProcess.model == null
                ? "vpcd"
                : baseConfig.postProcess.model.modelFamily;
    }

    private String getSelectedSampleAssetPath() {
        return selectedSample == null ? "speech/sample-1.mp3" : selectedSample.assetPath;
    }

    private String getSelectedSampleId() {
        return selectedSample == null ? "" : selectedSample.sampleId;
    }

    private String getSelectedSampleLabel() {
        return selectedSample == null ? "" : selectedSample.displayLabel;
    }

    private boolean areLiveControlsEnabled() {
        return baseConfig != null && baseConfig.ui != null && baseConfig.ui.liveControlsEnabled;
    }

    private boolean isInteractionLocked(AsrUiState state) {
        return state != null && (state.isInitializing || state.isSwitchingModel || state.isRunningSampleTest);
    }

    private int advanceEventGeneration() {
        return activeEventGeneration.incrementAndGet();
    }

    private String buildLaneSummary() {
        return defaultLaneDecision.summary
                + " | ASR=" + getSelectedAsrModelName()
                + " | Punc=" + getSelectedPunctuationModelName()
                + " | Mode=" + defaultLaneDecision.runtimeConfig.executionMode.name();
    }

    private List<AsrSampleCatalog.SampleOption> loadSampleOptions() {
        return AsrSampleCatalog.load();
    }

    private AsrSampleCatalog.SampleOption resolveSelectedSample(String preferredSampleId) {
        if (sampleOptions == null || sampleOptions.isEmpty()) {
            return null;
        }
        if (preferredSampleId != null) {
            for (AsrSampleCatalog.SampleOption option : sampleOptions) {
                if (preferredSampleId.equals(option.sampleId)) {
                    return option;
                }
            }
        }
        return sampleOptions.get(0);
    }

    private interface StateTransformer {
        AsrUiState transform(AsrUiState current);
    }
}
