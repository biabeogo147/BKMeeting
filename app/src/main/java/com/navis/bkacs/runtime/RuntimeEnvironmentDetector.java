package com.navis.bkacs.runtime;

import android.os.Build;

import com.navis.bkacs.BuildConfig;

import java.util.List;
import java.util.Locale;

public final class RuntimeEnvironmentDetector {
    public RuntimeTargetProfile detect() {
        return fromSnapshot(snapshot());
    }

    public RuntimeEnvironmentSnapshot snapshot() {
        String[] supportedAbis = Build.SUPPORTED_ABIS == null ? new String[0] : Build.SUPPORTED_ABIS.clone();
        String primaryAbi = supportedAbis.length == 0 ? "" : supportedAbis[0];
        return new RuntimeEnvironmentSnapshot(
                primaryAbi,
                supportedAbis,
                isProbablyEmulator(Build.FINGERPRINT, Build.HARDWARE),
                isQnnPackagedSurface(BuildConfig.RUNTIME_SURFACE, BuildConfig.QNN_RUNTIME_PACKAGED),
                Build.HARDWARE,
                Build.FINGERPRINT
        );
    }

    public static RuntimeTargetProfile fromSnapshot(RuntimeEnvironmentSnapshot snapshot) {
        if (snapshot == null) {
            return RuntimeTargetProfile.UNKNOWN_CPU_ONLY;
        }
        if (snapshot.emulator && supportsArm64(snapshot.supportedAbis)) {
            return RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64;
        }
        if (isArm64(snapshot.primaryAbi) && snapshot.qnnPackaged && !snapshot.emulator) {
            return RuntimeTargetProfile.ARM64_QNN_PACKAGED;
        }
        if (isArm64(snapshot.primaryAbi) || supportsArm64(snapshot.supportedAbis)) {
            return RuntimeTargetProfile.ARM64_CPU_COMPAT;
        }
        return RuntimeTargetProfile.UNKNOWN_CPU_ONLY;
    }

    static boolean isQnnPackagedSurface(String runtimeSurface, boolean qnnRuntimePackaged) {
        return qnnRuntimePackaged
                && runtimeSurface != null
                && "qnnArm64".equalsIgnoreCase(runtimeSurface.trim());
    }

    static boolean isProbablyEmulator(String fingerprint, String hardware) {
        String normalizedFingerprint = normalize(fingerprint);
        String normalizedHardware = normalize(hardware);
        return normalizedFingerprint.contains("sdk_gphone")
                || normalizedFingerprint.contains("generic")
                || normalizedHardware.contains("ranchu")
                || normalizedHardware.contains("goldfish");
    }

    private static boolean supportsArm64(List<String> supportedAbis) {
        if (supportedAbis == null) {
            return false;
        }
        for (String abi : supportedAbis) {
            if (isArm64(abi)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isArm64(String abi) {
        return "arm64-v8a".equalsIgnoreCase(normalize(abi));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.US);
    }
}
