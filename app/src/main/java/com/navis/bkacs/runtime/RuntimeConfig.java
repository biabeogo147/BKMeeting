package com.navis.bkacs.runtime;

public final class RuntimeConfig {
    public final ExecutionMode executionMode;
    public final String qnnBackendType;
    public final String htpPerformanceMode;
    public final boolean enableProfiling;

    public RuntimeConfig() {
        this(ExecutionMode.CPU_ONLY, "htp", "balanced", false);
    }

    public RuntimeConfig(
            ExecutionMode executionMode,
            String qnnBackendType,
            String htpPerformanceMode,
            boolean enableProfiling
    ) {
        this.executionMode = executionMode == null ? ExecutionMode.CPU_ONLY : executionMode;
        this.qnnBackendType = isBlank(qnnBackendType) ? "htp" : qnnBackendType.trim();
        this.htpPerformanceMode = isBlank(htpPerformanceMode) ? "balanced" : htpPerformanceMode.trim();
        this.enableProfiling = enableProfiling;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
