package com.navis.bkacs.asr.api;

public interface SpeechRecognizerEngine {
    void initialize(RecognizerConfig config);
    void start();
    void stop();
    void release();
    void setListener(RecognitionListener listener);

    interface RecognitionListener {
        void onEvent(RecognitionEvent event);
    }
}
