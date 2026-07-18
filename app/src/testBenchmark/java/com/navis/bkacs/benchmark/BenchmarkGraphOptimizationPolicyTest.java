package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;

import ai.onnxruntime.OrtSession;

import org.junit.Test;

/** Verifies that prepared benchmark artifacts are not optimized again on Android. */
public class BenchmarkGraphOptimizationPolicyTest {
    /** Return nothing after asserting the benchmark-only graph optimization level. */
    @Test
    public void disablesRuntimeGraphOptimizationForPreparedArtifacts() {
        assertEquals(
                OrtSession.SessionOptions.OptLevel.NO_OPT,
                BenchmarkGraphOptimizationPolicy.level()
        );
    }
}
