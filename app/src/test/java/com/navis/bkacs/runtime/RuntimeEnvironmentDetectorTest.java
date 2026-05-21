package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

public class RuntimeEnvironmentDetectorTest {
    @Test
    public void detect_translatedArm64Emulator_asCpuEmulator() {
        RuntimeEnvironmentSnapshot snapshot = new RuntimeEnvironmentSnapshot(
                "x86_64",
                new String[]{"x86_64", "arm64-v8a"},
                true,
                false
        );

        Assert.assertEquals(
                RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64,
                RuntimeEnvironmentDetector.fromSnapshot(snapshot)
        );
    }

    @Test
    public void detect_arm64PhysicalQnnPackage_asQnnCandidate() {
        RuntimeEnvironmentSnapshot snapshot = new RuntimeEnvironmentSnapshot(
                "arm64-v8a",
                new String[]{"arm64-v8a"},
                false,
                true
        );

        Assert.assertEquals(
                RuntimeTargetProfile.ARM64_QNN_PACKAGED,
                RuntimeEnvironmentDetector.fromSnapshot(snapshot)
        );
    }

    @Test
    public void detect_arm64WithoutQnnPackage_asCpuCompat() {
        RuntimeEnvironmentSnapshot snapshot = new RuntimeEnvironmentSnapshot(
                "arm64-v8a",
                new String[]{"arm64-v8a"},
                false,
                false
        );

        Assert.assertEquals(
                RuntimeTargetProfile.ARM64_CPU_COMPAT,
                RuntimeEnvironmentDetector.fromSnapshot(snapshot)
        );
    }
}
