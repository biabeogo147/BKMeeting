package com.navis.bkacs.asr.api;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

public class RecognitionSessionConfig {
    public final AsrConfig asr;
    public final PostProcessConfig postProcess;
    public final UiConfig ui;

    public RecognitionSessionConfig() {
        this(new AsrConfig(), new PostProcessConfig(), new UiConfig());
    }

    public RecognitionSessionConfig(AsrConfig asr, PostProcessConfig postProcess) {
        this(asr, postProcess, new UiConfig());
    }

    public RecognitionSessionConfig(AsrConfig asr, PostProcessConfig postProcess, UiConfig ui) {
        this.asr = asr == null ? new AsrConfig() : asr;
        this.postProcess = postProcess == null ? new PostProcessConfig() : postProcess;
        this.ui = ui == null ? new UiConfig() : ui;
    }

    public static class UiConfig {
        public final boolean liveControlsEnabled;

        public UiConfig() {
            this(true);
        }

        public UiConfig(boolean liveControlsEnabled) {
            this.liveControlsEnabled = liveControlsEnabled;
        }
    }
}
