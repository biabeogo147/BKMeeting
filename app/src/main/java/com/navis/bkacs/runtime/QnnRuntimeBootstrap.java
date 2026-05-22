package com.navis.bkacs.runtime;

import android.content.Context;

import com.navis.bkacs.BuildConfig;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class QnnRuntimeBootstrap {
    private static final String OFFICIAL_QNN_ABI = "arm64-v8a";
    private static final String[] OFFICIAL_PRELOAD_FROM_APK = {
            "vendor.qti.hardware.dsp@1.0.so"
    };
    private static final Set<String> LOADED_OFFICIAL_SUPPORT_LIBRARIES =
            Collections.synchronizedSet(new HashSet<String>());
    private static volatile Context applicationContext;

    private QnnRuntimeBootstrap() {
    }

    public static void registerContext(Context context) {
        if (context == null) {
            return;
        }
        Context resolvedContext = context.getApplicationContext() == null ? context : context.getApplicationContext();
        applicationContext = resolvedContext;
    }

    public static void prepare(RuntimeConfig runtimeConfig) throws IOException {
        if (!QnnRuntimeSurfaceContract.usesOfficialAndroidQnn(
                BuildConfig.RUNTIME_SURFACE,
                BuildConfig.QNN_RUNTIME_PACKAGED
        )) {
            return;
        }
        prepareOfficialSupportLibraries();
    }

    private static void prepareOfficialSupportLibraries() throws IOException {
        Context context = applicationContext;
        if (context == null) {
            return;
        }
        File supportDirectory = new File(
                context.getDir("qnn-official-support", Context.MODE_PRIVATE),
                OFFICIAL_QNN_ABI
        );

        for (String libraryName : OFFICIAL_PRELOAD_FROM_APK) {
            if (LOADED_OFFICIAL_SUPPORT_LIBRARIES.contains(libraryName)) {
                continue;
            }
            File extractedLibrary = PackagedNativeLibraryExtractor.extractLibrary(
                    context.getApplicationInfo().sourceDir,
                    OFFICIAL_QNN_ABI,
                    libraryName,
                    supportDirectory
            );
            if (extractedLibrary == null) {
                continue;
            }
            try {
                System.load(extractedLibrary.getAbsolutePath());
                LOADED_OFFICIAL_SUPPORT_LIBRARIES.add(libraryName);
            } catch (UnsatisfiedLinkError error) {
                throw new IOException("Unable to preload official QNN support library " + libraryName, error);
            }
        }
    }
}
