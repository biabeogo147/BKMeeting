package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

public class QnnRuntimeSurfaceContractTest {
    @Test
    public void qnnOfficialSurface_isTheOnlyRecognizedPackagedLane() {
        Assert.assertTrue(QnnRuntimeSurfaceContract.isQnnPackagedSurface("qnnOfficialArm64", true));
        Assert.assertTrue(QnnRuntimeSurfaceContract.usesOfficialAndroidQnn("qnnOfficialArm64", true));
    }

    @Test
    public void unsupportedSurface_isNotTreatedAsOfficialQnnLane() {
        Assert.assertFalse(QnnRuntimeSurfaceContract.isQnnPackagedSurface("legacyUnsupportedLane", true));
        Assert.assertFalse(QnnRuntimeSurfaceContract.usesOfficialAndroidQnn("legacyUnsupportedLane", true));
    }
}
