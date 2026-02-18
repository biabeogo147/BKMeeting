package com.navis.bkacs.asr.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;

public class AsrViewModel extends ViewModel {
    private final SpeechRecognizerEngine engine;
    private final MutableLiveData<AsrUiState> uiState = new MutableLiveData<>(new AsrUiState());

    public AsrViewModel(SpeechRecognizerEngine engine) {
        this.engine = engine;
        this.engine.setListener(this::reduce);
    }

    public LiveData<AsrUiState> getUiState() {
        return uiState;
    }

    public void initialize(RecognizerConfig config) {
        engine.initialize(config);
    }

    public void startRecognition() {
        engine.start();
    }

    public void stopRecognition() {
        engine.stop();
    }

    @Override
    protected void onCleared() {
        engine.release();
        super.onCleared();
    }

    private void reduce(RecognitionEvent event) {
        AsrUiState current = uiState.getValue() == null ? new AsrUiState() : uiState.getValue();

        if (event instanceof RecognitionEvent.PartialResult) {
            RecognitionEvent.PartialResult partial = (RecognitionEvent.PartialResult) event;
            uiState.postValue(new AsrUiState(current.state, partial.getText(), current.finalText, null));
            return;
        }

        if (event instanceof RecognitionEvent.FinalResult) {
            RecognitionEvent.FinalResult result = (RecognitionEvent.FinalResult) event;
            uiState.postValue(new AsrUiState(current.state, "", result.getText(), null));
            return;
        }

        if (event instanceof RecognitionEvent.StateChanged) {
            RecognizerState state = ((RecognitionEvent.StateChanged) event).getState();
            uiState.postValue(new AsrUiState(state, current.realtimeText, current.finalText, current.lastError));
            return;
        }

        if (event instanceof RecognitionEvent.Error) {
            RecognitionEvent.Error error = (RecognitionEvent.Error) event;
            uiState.postValue(new AsrUiState(current.state, current.realtimeText, current.finalText, error.getCode() + ": " + error.getMessage()));
        }
    }
}
