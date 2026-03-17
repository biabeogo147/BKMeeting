package com.navis.bkacs.asr.api;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

public interface SpeechRecognizerEngine {
    void initialize(RecognitionSessionConfig config);
    void reconfigure(RecognitionSessionConfig config);
    void updatePostProcessModel(PostProcessConfig.ModelConfig modelConfig);
    void runSample(String assetPath);
    void start();
    void stop();
    void release();
    void setListener(RecognitionListener listener);

    interface RecognitionListener {
        void onEvent(RecognitionEvent event);
    }
}
