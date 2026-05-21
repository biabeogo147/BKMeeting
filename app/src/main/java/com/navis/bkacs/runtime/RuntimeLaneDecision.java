package com.navis.bkacs.runtime;

public final class RuntimeLaneDecision {
    public final RuntimeTargetProfile targetProfile;
    public final String asrModelName;
    public final String punctuationNamespace;
    public final RuntimeConfig runtimeConfig;
    public final String summary;

    public RuntimeLaneDecision(
            RuntimeTargetProfile targetProfile,
            String asrModelName,
            String punctuationNamespace,
            RuntimeConfig runtimeConfig,
            String summary
    ) {
        this.targetProfile = targetProfile == null ? RuntimeTargetProfile.UNKNOWN_CPU_ONLY : targetProfile;
        this.asrModelName = asrModelName == null ? "" : asrModelName;
        this.punctuationNamespace = punctuationNamespace == null ? "" : punctuationNamespace;
        this.runtimeConfig = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        this.summary = summary == null ? "" : summary;
    }
}
