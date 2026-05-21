package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

import java.util.Map;

public class QnnProviderOptionsTest {
    @Test
    public void htpOptionsUseBackendPathWithoutBackendType() {
        RuntimeConfig config = new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "burst", true);

        Map<String, String> options = QnnProviderOptions.forProvider(RuntimeProvider.QNN_HTP, config);

        Assert.assertEquals("libQnnHtp.so", options.get("backend_path"));
        Assert.assertFalse(options.containsKey("backend_type"));
        Assert.assertEquals("burst", options.get("htp_performance_mode"));
        Assert.assertEquals("basic", options.get("profiling_level"));
    }

    @Test
    public void qnnCpuOptionsUseBackendPathWithoutBackendTypeOrHtpPerformanceMode() {
        RuntimeConfig config = new RuntimeConfig(ExecutionMode.QNN_CPU_TEST, "cpu", "balanced", false);

        Map<String, String> options = QnnProviderOptions.forProvider(RuntimeProvider.QNN_CPU, config);

        Assert.assertEquals("libQnnCpu.so", options.get("backend_path"));
        Assert.assertFalse(options.containsKey("backend_type"));
        Assert.assertFalse(options.containsKey("htp_performance_mode"));
        Assert.assertEquals("off", options.get("profiling_level"));
    }

    @Test
    public void htpOptionsIncludeOptionalDeviceHintsWhenProvided() {
        RuntimeConfig config = new RuntimeConfig(
                ExecutionMode.QNN_HTP_STRICT,
                "htp",
                "balanced",
                false,
                "warning",
                0,
                36,
                69,
                0
        );

        Map<String, String> options = QnnProviderOptions.forProvider(RuntimeProvider.QNN_HTP, config);

        Assert.assertEquals("36", options.get("soc_model"));
        Assert.assertEquals("69", options.get("htp_arch"));
        Assert.assertEquals("0", options.get("device_id"));
    }
}
