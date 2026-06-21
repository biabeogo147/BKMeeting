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
                        "zipformer/precompiled_qnn_onnx",
                        "models/punctuation/vpcd/vpcd_balanced",
                        new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false),
                        "Detected target: arm64 qnn packaged -> AI Hub precompiled ASR lane + CPU punctuation"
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
                "zipformer/fp32",
                "models/punctuation/vpcd/vpcd_balanced",
                new RuntimeConfig(),
                summary
        );
    }
}
