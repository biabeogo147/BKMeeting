package com.navis.bkacs.runtime;

public final class RuntimeLaneDecision {
    public final RuntimeTargetProfile targetProfile;
    public final RuntimeConfig runtimeConfig;
    public final String summary;

    public RuntimeLaneDecision(
            RuntimeTargetProfile targetProfile,
            RuntimeConfig runtimeConfig,
            String summary
    ) {
        this.targetProfile = targetProfile == null ? RuntimeTargetProfile.UNKNOWN_CPU_ONLY : targetProfile;
        this.runtimeConfig = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        this.summary = summary == null ? "" : summary;
    }
}
