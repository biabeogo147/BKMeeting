package com.navis.bkacs.runtime;

public final class QnnRuntimeSurfaceContract {
    public static final String OFFICIAL_QNN_ARM64 = "qnnOfficialArm64";

    private QnnRuntimeSurfaceContract() {
    }

    public static boolean isQnnPackagedSurface(String runtimeSurface, boolean qnnRuntimePackaged) {
        return qnnRuntimePackaged
                && OFFICIAL_QNN_ARM64.equalsIgnoreCase(normalize(runtimeSurface));
    }

    public static boolean usesOfficialAndroidQnn(String runtimeSurface, boolean qnnRuntimePackaged) {
        return qnnRuntimePackaged
                && OFFICIAL_QNN_ARM64.equalsIgnoreCase(normalize(runtimeSurface));
    }

    private static String normalize(String runtimeSurface) {
        return runtimeSurface == null ? "" : runtimeSurface.trim();
    }
}
