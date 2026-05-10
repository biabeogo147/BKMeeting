package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

import java.util.Map;

public class QnnProviderOptionsTest {
    @Test
    public void htpOptionsIncludeBackendAndPerformanceMode() {
        RuntimeConfig config = new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "burst", true);

        Map<String, String> options = QnnProviderOptions.forProvider(RuntimeProvider.QNN_HTP, config);

        Assert.assertEquals("htp", options.get("backend_type"));
        Assert.assertEquals("burst", options.get("htp_performance_mode"));
        Assert.assertEquals("basic", options.get("profiling_level"));
    }

    @Test
    public void qnnCpuOptionsUseCpuBackendWithoutHtpPerformanceMode() {
        RuntimeConfig config = new RuntimeConfig(ExecutionMode.QNN_CPU_TEST, "cpu", "balanced", false);

        Map<String, String> options = QnnProviderOptions.forProvider(RuntimeProvider.QNN_CPU, config);

        Assert.assertEquals("cpu", options.get("backend_type"));
        Assert.assertFalse(options.containsKey("htp_performance_mode"));
        Assert.assertEquals("off", options.get("profiling_level"));
    }
}
