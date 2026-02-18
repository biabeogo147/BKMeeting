package com.navis.bkacs.asr.ui;

import com.navis.bkacs.asr.api.RecognizerState;

public class AsrUiState {
    public final RecognizerState state;
    public final String realtimeText;
    public final String finalText;
    public final String lastError;

    public AsrUiState() {
        this(RecognizerState.IDLE, "", "", null);
    }

    public AsrUiState(RecognizerState state, String realtimeText, String finalText, String lastError) {
        this.state = state;
        this.realtimeText = realtimeText;
        this.finalText = finalText;
        this.lastError = lastError;
    }
}
