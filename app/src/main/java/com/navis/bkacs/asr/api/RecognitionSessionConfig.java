package com.navis.bkacs.asr.api;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

public class RecognitionSessionConfig {
    public final AsrConfig asr;
    public final PostProcessConfig postProcess;

    public RecognitionSessionConfig() {
        this(new AsrConfig(), new PostProcessConfig());
    }

    public RecognitionSessionConfig(AsrConfig asr, PostProcessConfig postProcess) {
        this.asr = asr == null ? new AsrConfig() : asr;
        this.postProcess = postProcess == null ? new PostProcessConfig() : postProcess;
    }
}
