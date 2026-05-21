package com.navis.bkacs.runtime;

import java.util.LinkedHashMap;
import java.util.Map;

public final class QnnProviderOptions {
    private static final String HTP_BACKEND_LIBRARY = "libQnnHtp.so";
    private static final String CPU_BACKEND_LIBRARY = "libQnnCpu.so";

    private QnnProviderOptions() {
    }

    public static Map<String, String> forProvider(RuntimeProvider provider, RuntimeConfig config) {
        RuntimeConfig runtimeConfig = config == null ? new RuntimeConfig() : config;
        Map<String, String> options = new LinkedHashMap<>();
        if (provider == RuntimeProvider.QNN_CPU) {
            options.put("backend_path", QnnHtpRuntimeEnvironment.resolvePreparedLibraryPath(CPU_BACKEND_LIBRARY));
        } else if (provider == RuntimeProvider.QNN_HTP) {
            options.put("backend_path", QnnHtpRuntimeEnvironment.resolvePreparedLibraryPath(HTP_BACKEND_LIBRARY));
            options.put("htp_performance_mode", runtimeConfig.htpPerformanceMode);
            if (runtimeConfig.qnnSocModel > 0) {
                options.put("soc_model", String.valueOf(runtimeConfig.qnnSocModel));
            }
            if (runtimeConfig.qnnHtpArch > 0) {
                options.put("htp_arch", String.valueOf(runtimeConfig.qnnHtpArch));
                options.put("device_id", String.valueOf(runtimeConfig.qnnDeviceId));
            }
        }
        options.put("profiling_level", runtimeConfig.enableProfiling ? "basic" : "off");
        return options;
    }
}
