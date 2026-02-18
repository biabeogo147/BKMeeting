package com.navis.bkacs.asr.pipeline;

import android.content.Context;

import com.navis.bkacs.asr.api.SpeechRecognizerEngine;

public final class AsrEngineFactory {
    private AsrEngineFactory() {}

    public static SpeechRecognizerEngine create(Context context) {
        return new StreamingAsrOrchestrator(context, BackpressurePolicy.DROP_OLDEST);
    }
}
