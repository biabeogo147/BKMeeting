package com.navis.bkacs.benchmark;

import ai.onnxruntime.OrtSession;

/** Defines the Android graph optimization policy for prepared benchmark artifacts. */
final class BenchmarkGraphOptimizationPolicy {
    private BenchmarkGraphOptimizationPolicy() {
    }

    /** Return the runtime optimization level that preserves the prepared ONNX graph. */
    static OrtSession.SessionOptions.OptLevel level() {
        return OrtSession.SessionOptions.OptLevel.NO_OPT;
    }
}
