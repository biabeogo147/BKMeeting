package com.navis.bkacs.runtime;

import java.util.LinkedHashMap;
import java.util.Map;

public final class QnnProviderOptions {
    private QnnProviderOptions() {
    }

    public static Map<String, String> forProvider(RuntimeProvider provider, RuntimeConfig config) {
        RuntimeConfig runtimeConfig = config == null ? new RuntimeConfig() : config;
        Map<String, String> options = new LinkedHashMap<>();
        if (provider == RuntimeProvider.QNN_CPU) {
            options.put("backend_type", "cpu");
        } else if (provider == RuntimeProvider.QNN_HTP) {
            options.put("backend_type", "htp");
            options.put("htp_performance_mode", runtimeConfig.htpPerformanceMode);
        }
        options.put("profiling_level", runtimeConfig.enableProfiling ? "basic" : "off");
        return options;
    }
}
