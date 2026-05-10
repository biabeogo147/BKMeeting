package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

public class RuntimeConfigTest {
    @Test
    public void defaultRuntimeConfigIsCpuSafe() {
        RuntimeConfig config = new RuntimeConfig();

        Assert.assertEquals(ExecutionMode.CPU_ONLY, config.executionMode);
        Assert.assertEquals("htp", config.qnnBackendType);
        Assert.assertEquals("balanced", config.htpPerformanceMode);
        Assert.assertFalse(config.enableProfiling);
        Assert.assertEquals("warning", config.ortSessionLogLevel);
        Assert.assertEquals(0, config.ortSessionLogVerbosityLevel);
        Assert.assertEquals(0, config.qnnSocModel);
        Assert.assertEquals(0, config.qnnHtpArch);
        Assert.assertEquals(0, config.qnnDeviceId);
    }

    @Test
    public void customRuntimeConfigPreservesValues() {
        RuntimeConfig config = new RuntimeConfig(
                ExecutionMode.AUTO_QNN_HTP_THEN_CPU,
                "cpu",
                "burst",
                true,
                "verbose",
                3
        );

        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, config.executionMode);
        Assert.assertEquals("cpu", config.qnnBackendType);
        Assert.assertEquals("burst", config.htpPerformanceMode);
        Assert.assertTrue(config.enableProfiling);
        Assert.assertEquals("verbose", config.ortSessionLogLevel);
        Assert.assertEquals(3, config.ortSessionLogVerbosityLevel);
        Assert.assertEquals(0, config.qnnSocModel);
        Assert.assertEquals(0, config.qnnHtpArch);
        Assert.assertEquals(0, config.qnnDeviceId);
    }

    @Test
    public void qnnDeviceHintsPreserveValues() {
        RuntimeConfig config = new RuntimeConfig(
                ExecutionMode.QNN_HTP_STRICT,
                "htp",
                "balanced",
                false,
                "warning",
                1,
                36,
                69,
                0
        );

        Assert.assertEquals(36, config.qnnSocModel);
        Assert.assertEquals(69, config.qnnHtpArch);
        Assert.assertEquals(0, config.qnnDeviceId);
    }
}
