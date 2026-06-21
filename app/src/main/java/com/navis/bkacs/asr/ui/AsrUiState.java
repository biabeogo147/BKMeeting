package com.navis.bkacs.asr.ui;

import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.TokenTimestamp;

import java.util.Collections;
import java.util.List;

public class AsrUiState {
    public final RecognizerState state;
    public final String realtimeText;
    public final String finalText;
    public final String rawFinalText;
    public final List<TokenTimestamp> tokens;
    public final String selectedAsrModelName;
    public final String selectedPunctuationModelName;
    public final String selectedSampleId;
    public final String selectedSampleLabel;
    public final boolean isInitializing;
    public final boolean isSwitchingModel;
    public final boolean isRunningSampleTest;
    public final boolean liveControlsEnabled;
    public final String runtimeTargetProfile;
    public final String runtimeLaneSummary;
    public final String lastError;
    public final boolean isFinalPromotionPending;

    public AsrUiState() {
        this(
                RecognizerState.IDLE,
                "",
                "",
                "",
                Collections.emptyList(),
                "",
                "",
                "",
                "",
                false,
                false,
                false,
                true,
                "",
                "",
                null,
                false
        );
    }

    public AsrUiState(
            RecognizerState state,
            String realtimeText,
            String finalText,
            List<TokenTimestamp> tokens,
            String selectedAsrModelName,
            String selectedPunctuationModelName,
            String selectedSampleId,
            String selectedSampleLabel,
            boolean isInitializing,
            boolean isSwitchingModel,
            boolean isRunningSampleTest,
            boolean liveControlsEnabled,
            String lastError
    ) {
        this(
                state,
                realtimeText,
                finalText,
                "",
                tokens,
                selectedAsrModelName,
                selectedPunctuationModelName,
                selectedSampleId,
                selectedSampleLabel,
                isInitializing,
                isSwitchingModel,
                isRunningSampleTest,
                liveControlsEnabled,
                "",
                "",
                lastError,
                false
        );
    }

    public AsrUiState(
            RecognizerState state,
            String realtimeText,
            String finalText,
            String rawFinalText,
            List<TokenTimestamp> tokens,
            String selectedAsrModelName,
            String selectedPunctuationModelName,
            String selectedSampleId,
            String selectedSampleLabel,
            boolean isInitializing,
            boolean isSwitchingModel,
            boolean isRunningSampleTest,
            boolean liveControlsEnabled,
            String runtimeTargetProfile,
            String runtimeLaneSummary,
            String lastError,
            boolean isFinalPromotionPending
    ) {
        this.state = state;
        this.realtimeText = realtimeText;
        this.finalText = finalText;
        this.rawFinalText = rawFinalText == null ? "" : rawFinalText;
        this.tokens = tokens == null ? Collections.emptyList() : tokens;
        this.selectedAsrModelName = selectedAsrModelName == null ? "" : selectedAsrModelName;
        this.selectedPunctuationModelName = selectedPunctuationModelName == null ? "" : selectedPunctuationModelName;
        this.selectedSampleId = selectedSampleId == null ? "" : selectedSampleId;
        this.selectedSampleLabel = selectedSampleLabel == null ? "" : selectedSampleLabel;
        this.isInitializing = isInitializing;
        this.isSwitchingModel = isSwitchingModel;
        this.isRunningSampleTest = isRunningSampleTest;
        this.liveControlsEnabled = liveControlsEnabled;
        this.runtimeTargetProfile = runtimeTargetProfile == null ? "" : runtimeTargetProfile;
        this.runtimeLaneSummary = runtimeLaneSummary == null ? "" : runtimeLaneSummary;
        this.lastError = lastError;
        this.isFinalPromotionPending = isFinalPromotionPending;
    }
}
