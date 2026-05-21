package com.navis.bkacs.runtime;

public enum RuntimeTargetProfile {
    EMULATOR_TRANSLATED_ARM64("emulator translated arm64"),
    ARM64_CPU_COMPAT("arm64 cpu compat"),
    ARM64_QNN_PACKAGED("arm64 qnn packaged"),
    UNKNOWN_CPU_ONLY("unknown cpu-only");

    public final String label;

    RuntimeTargetProfile(String label) {
        this.label = label;
    }
}
