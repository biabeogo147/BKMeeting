package com.navis.bkacs.asr.api;

public interface SpeechRecognizerEngine {
    void initialize(RecognitionSessionConfig config);
    void reconfigure(RecognitionSessionConfig config);
    void runSample(String assetPath);
    void start();
    void stop();
    void release();
    void setListener(RecognitionListener listener);

    interface RecognitionListener {
        void onEvent(RecognitionEvent event);
    }
}
