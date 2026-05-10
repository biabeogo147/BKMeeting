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
    }

    @Test
    public void customRuntimeConfigPreservesValues() {
        RuntimeConfig config = new RuntimeConfig(
                ExecutionMode.AUTO_QNN_HTP_THEN_CPU,
                "cpu",
                "burst",
                true
        );

        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, config.executionMode);
        Assert.assertEquals("cpu", config.qnnBackendType);
        Assert.assertEquals("burst", config.htpPerformanceMode);
        Assert.assertTrue(config.enableProfiling);
    }
}
