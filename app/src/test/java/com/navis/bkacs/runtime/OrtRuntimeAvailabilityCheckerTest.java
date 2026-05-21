package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

public class OrtRuntimeAvailabilityCheckerTest {
    @Test
    public void successfulProbe_isReportedAvailable() {
        OrtRuntimeAvailabilityChecker.Availability availability = new OrtRuntimeAvailabilityChecker()
                .check(() -> {
                    // no-op
                });

        Assert.assertTrue(availability.available);
        Assert.assertEquals("", availability.reason);
    }

    @Test
    public void missingOrtJni_isReportedNotThrown() {
        OrtRuntimeAvailabilityChecker.Availability availability = new OrtRuntimeAvailabilityChecker()
                .check(() -> {
                    throw new UnsatisfiedLinkError("dlopen failed: library \"libonnxruntime4j_jni.so\" not found");
                });

        Assert.assertFalse(availability.available);
        Assert.assertTrue(availability.reason.contains("libonnxruntime4j_jni.so"));
    }
}
