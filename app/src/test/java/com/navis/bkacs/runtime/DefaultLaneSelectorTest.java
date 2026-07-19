package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

public class DefaultLaneSelectorTest {
    @Test
    public void emulatorDefaultsToCpuBaseline() {
        RuntimeLaneDecision decision = DefaultLaneSelector.select(RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64);

        Assert.assertEquals(RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64, decision.targetProfile);
        Assert.assertEquals(ExecutionMode.CPU_ONLY, decision.runtimeConfig.executionMode);
    }

    @Test
    public void arm64QnnPackageRequiresStrictHtpForBothModels() {
        RuntimeLaneDecision decision = DefaultLaneSelector.select(RuntimeTargetProfile.ARM64_QNN_PACKAGED);

        Assert.assertEquals(RuntimeTargetProfile.ARM64_QNN_PACKAGED, decision.targetProfile);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, decision.runtimeConfig.executionMode);
    }
}
