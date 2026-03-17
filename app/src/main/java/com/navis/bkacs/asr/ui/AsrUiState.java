package com.navis.bkacs.asr.ui;

import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.TokenTimestamp;

import java.util.Collections;
import java.util.List;

public class AsrUiState {
    public final RecognizerState state;
    public final String realtimeText;
    public final String finalText;
    public final List<TokenTimestamp> tokens;
    public final String selectedAsrModelName;
    public final String selectedPunctuationModelName;
    public final boolean isInitializing;
    public final boolean isSwitchingModel;
    public final boolean isRunningSampleTest;
    public final String lastError;
    public final String userMessage;

    public AsrUiState() {
        this(
                RecognizerState.IDLE,
                "",
                "",
                Collections.emptyList(),
                "",
                "",
                false,
                false,
                false,
                null,
                null
        );
    }

    public AsrUiState(
            RecognizerState state,
            String realtimeText,
            String finalText,
            List<TokenTimestamp> tokens,
            String selectedAsrModelName,
            String selectedPunctuationModelName,
            boolean isInitializing,
            boolean isSwitchingModel,
            boolean isRunningSampleTest,
            String lastError,
            String userMessage
    ) {
        this.state = state;
        this.realtimeText = realtimeText;
        this.finalText = finalText;
        this.tokens = tokens == null ? Collections.emptyList() : tokens;
        this.selectedAsrModelName = selectedAsrModelName == null ? "" : selectedAsrModelName;
        this.selectedPunctuationModelName = selectedPunctuationModelName == null ? "" : selectedPunctuationModelName;
        this.isInitializing = isInitializing;
        this.isSwitchingModel = isSwitchingModel;
        this.isRunningSampleTest = isRunningSampleTest;
        this.lastError = lastError;
        this.userMessage = userMessage;
    }
}
