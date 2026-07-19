package com.navis.bkacs.runtime;

public final class DefaultLaneSelector {
    private DefaultLaneSelector() {
    }

    public static RuntimeLaneDecision select(RuntimeTargetProfile targetProfile) {
        RuntimeTargetProfile profile = targetProfile == null
                ? RuntimeTargetProfile.UNKNOWN_CPU_ONLY
                : targetProfile;
        switch (profile) {
            case ARM64_QNN_PACKAGED:
                return new RuntimeLaneDecision(
                        profile,
                        new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false),
                        "Detected target: arm64 qnn packaged -> strict canonical QNN HTP models"
                );
            case EMULATOR_TRANSLATED_ARM64:
                return cpuCompatDecision(
                        profile,
                        "Detected target: emulator translated arm64 -> CPU baseline"
                );
            case ARM64_CPU_COMPAT:
                return cpuCompatDecision(
                        profile,
                        "Detected target: arm64 cpu compat -> CPU baseline"
                );
            case UNKNOWN_CPU_ONLY:
            default:
                return cpuCompatDecision(
                        profile,
                        "Detected target: unknown cpu-only -> CPU baseline"
                );
        }
    }

    private static RuntimeLaneDecision cpuCompatDecision(
            RuntimeTargetProfile targetProfile,
            String summary
    ) {
        return new RuntimeLaneDecision(
                targetProfile,
                new RuntimeConfig(),
                summary + " with canonical FP32 models"
        );
    }
}
