package com.navis.bkacs.runtime;

public final class RuntimeConfig {
    public final ExecutionMode executionMode;
    public final String qnnBackendType;
    public final String htpPerformanceMode;
    public final boolean enableProfiling;
    public final String ortSessionLogLevel;
    public final int ortSessionLogVerbosityLevel;
    public final int qnnSocModel;
    public final int qnnHtpArch;
    public final int qnnDeviceId;

    public RuntimeConfig() {
        this(ExecutionMode.CPU_ONLY, "htp", "balanced", false);
    }

    public RuntimeConfig(
            ExecutionMode executionMode,
            String qnnBackendType,
            String htpPerformanceMode,
            boolean enableProfiling
    ) {
        this(executionMode, qnnBackendType, htpPerformanceMode, enableProfiling, "warning", 0);
    }

    public RuntimeConfig(
            ExecutionMode executionMode,
            String qnnBackendType,
            String htpPerformanceMode,
            boolean enableProfiling,
            String ortSessionLogLevel,
            int ortSessionLogVerbosityLevel
    ) {
        this(executionMode, qnnBackendType, htpPerformanceMode, enableProfiling,
                ortSessionLogLevel, ortSessionLogVerbosityLevel, 0, 0, 0);
    }

    public RuntimeConfig(
            ExecutionMode executionMode,
            String qnnBackendType,
            String htpPerformanceMode,
            boolean enableProfiling,
            String ortSessionLogLevel,
            int ortSessionLogVerbosityLevel,
            int qnnSocModel,
            int qnnHtpArch,
            int qnnDeviceId
    ) {
        this.executionMode = executionMode == null ? ExecutionMode.CPU_ONLY : executionMode;
        this.qnnBackendType = isBlank(qnnBackendType) ? "htp" : qnnBackendType.trim();
        this.htpPerformanceMode = isBlank(htpPerformanceMode) ? "balanced" : htpPerformanceMode.trim();
        this.enableProfiling = enableProfiling;
        this.ortSessionLogLevel = isBlank(ortSessionLogLevel) ? "warning" : ortSessionLogLevel.trim().toLowerCase();
        this.ortSessionLogVerbosityLevel = Math.max(0, ortSessionLogVerbosityLevel);
        this.qnnSocModel = Math.max(0, qnnSocModel);
        this.qnnHtpArch = Math.max(0, qnnHtpArch);
        this.qnnDeviceId = Math.max(0, qnnDeviceId);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
