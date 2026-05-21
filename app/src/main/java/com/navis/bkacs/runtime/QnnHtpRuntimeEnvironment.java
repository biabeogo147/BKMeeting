package com.navis.bkacs.runtime;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.res.AssetManager;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class QnnHtpRuntimeEnvironment {
    private static final String TAG = "QnnHtpRuntimeEnv";
    static final String HEXAGON_ASSET_DIR = "qnn/hexagon";
    static final String LOCAL_HEXAGON_SUBDIR = "qnn/hexagon";
    private static final String[] ADSP_FALLBACK_DIRS = new String[]{
            "/vendor/dsp/cdsp",
            "/vendor/lib/rfsa/adsp",
            "/system/lib/rfsa/adsp",
            "/dsp"
    };
    private static final String[] LD_FALLBACK_DIRS = new String[]{
            "/vendor/dsp/cdsp",
            "/vendor/lib64"
    };
    private static final String QNN_SYSTEM_LIBRARY = "libQnnSystem.so";
    private static final String QNN_PREPARE_LIBRARY = "libQnnHtpPrepare.so";

    private static volatile Context appContext;
    private static volatile String preparedNativeLibraryDir;
    private static final Set<String> loadedNativeLibraries = new LinkedHashSet<>();

    private QnnHtpRuntimeEnvironment() {
    }

    public static void registerContext(Context context) {
        if (context == null) {
            return;
        }
        Context applicationContext = context.getApplicationContext();
        appContext = applicationContext == null ? context : applicationContext;
    }

    public static void prepare(RuntimeConfig runtimeConfig) throws IOException {
        if (!requiresPreparation(runtimeConfig)) {
            return;
        }

        Context context = appContext;
        if (context == null) {
            throw new IOException("QNN HTP runtime requires an Android application context before session creation.");
        }

        ApplicationInfo applicationInfo = context.getApplicationInfo();
        String nativeLibraryDir = applicationInfo == null ? null : applicationInfo.nativeLibraryDir;
        if (isBlank(nativeLibraryDir)) {
            throw new IOException("QNN nativeLibraryDir is unavailable for HTP runtime preparation.");
        }
        preparedNativeLibraryDir = nativeLibraryDir;

        File filesDir = context.getFilesDir();
        if (filesDir == null) {
            throw new IOException("QNN filesDir is unavailable for HTP runtime preparation.");
        }

        File hexagonDir = new File(filesDir, LOCAL_HEXAGON_SUBDIR);
        String[] copiedSkels = copySkelAssets(context.getAssets(), hexagonDir);
        if (copiedSkels.length == 0) {
            throw new IOException("No QNN HTP Skel assets packaged under " + HEXAGON_ASSET_DIR + ".");
        }

        String adspLibraryPath = buildAdspLibraryPath(hexagonDir.getAbsolutePath());
        String existingLdLibraryPath = System.getenv("LD_LIBRARY_PATH");
        String ldLibraryPath = buildLdLibraryPath(
                nativeLibraryDir,
                hexagonDir.getAbsolutePath(),
                existingLdLibraryPath
        );

        Log.i(TAG, "nativeLibraryDir=" + nativeLibraryDir);
        Log.i(TAG, "existingLD_LIBRARY_PATH=" + existingLdLibraryPath);
        Log.i(TAG, "computedADSP_LIBRARY_PATH=" + adspLibraryPath);
        Log.i(TAG, "computedLD_LIBRARY_PATH=" + ldLibraryPath);

        setEnv("ADSP_LIBRARY_PATH", adspLibraryPath);
        setEnv(
                "LD_LIBRARY_PATH",
                ldLibraryPath
        );

        Log.i(
                TAG,
                "Prepared HTP runtime with "
                        + copiedSkels.length
                        + " skel assets at "
                        + hexagonDir.getAbsolutePath()
        );
    }

    static boolean requiresPreparation(RuntimeConfig runtimeConfig) {
        RuntimeConfig activeRuntime = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        if (!"htp".equalsIgnoreCase(activeRuntime.qnnBackendType)) {
            return false;
        }
        return activeRuntime.executionMode == ExecutionMode.AUTO_QNN_HTP_THEN_CPU
                || activeRuntime.executionMode == ExecutionMode.QNN_HTP_STRICT;
    }

    static String buildAdspLibraryPath(String localHexagonDir) {
        Set<String> entries = new LinkedHashSet<>();
        addEntry(entries, localHexagonDir);
        for (String directory : ADSP_FALLBACK_DIRS) {
            addEntry(entries, directory);
        }
        return String.join(";", entries);
    }

    static String buildLdLibraryPath(
            String nativeLibraryDir,
            String localHexagonDir,
            String existingValue
    ) {
        Set<String> entries = new LinkedHashSet<>();
        addEntry(entries, nativeLibraryDir);
        addEntry(entries, localHexagonDir);
        for (String directory : LD_FALLBACK_DIRS) {
            addEntry(entries, directory);
        }
        if (!isBlank(existingValue)) {
            for (String entry : existingValue.split(":")) {
                addEntry(entries, entry);
            }
        }
        return String.join(":", entries);
    }

    static String[] selectCompanionLibraries(String[] fileNames, int requestedHtpArch) {
        if (fileNames == null || fileNames.length == 0) {
            return new String[0];
        }

        return Arrays.stream(fileNames)
                .filter(fileName -> shouldPreloadLibrary(fileName, requestedHtpArch))
                .sorted(Comparator
                        .comparingInt(QnnHtpRuntimeEnvironment::companionLibraryPriority)
                        .thenComparing(String::compareTo))
                .toArray(String[]::new);
    }

    public static String resolvePreparedLibraryPath(String libraryName) {
        if (isBlank(libraryName) || isBlank(preparedNativeLibraryDir)) {
            return libraryName;
        }
        File libraryFile = new File(preparedNativeLibraryDir, libraryName);
        if (!libraryFile.isFile()) {
            return libraryName;
        }
        return libraryFile.getAbsolutePath();
    }

    private static void preloadCompanionLibraries(String nativeLibraryDir, RuntimeConfig runtimeConfig) throws IOException {
        File libraryDir = new File(nativeLibraryDir);
        RuntimeConfig activeRuntime = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        String[] selectedLibraries = selectCompanionLibraries(libraryDir.list(), activeRuntime.qnnHtpArch);
        if (selectedLibraries.length == 0) {
            throw new IOException("No QNN companion libraries found under " + nativeLibraryDir + ".");
        }

        for (String libraryName : selectedLibraries) {
            File libraryFile = new File(libraryDir, libraryName);
            String absolutePath = libraryFile.getAbsolutePath();
            synchronized (loadedNativeLibraries) {
                if (loadedNativeLibraries.contains(absolutePath)) {
                    continue;
                }
                try {
                    System.load(absolutePath);
                    loadedNativeLibraries.add(absolutePath);
                    Log.i(TAG, "Preloaded QNN companion library " + absolutePath);
                } catch (UnsatisfiedLinkError error) {
                    throw new IOException("Failed to preload QNN companion library " + absolutePath + ".", error);
                }
            }
        }
    }

    private static String[] copySkelAssets(AssetManager assetManager, File outputDir) throws IOException {
        String[] assets = assetManager.list(HEXAGON_ASSET_DIR);
        if (assets == null || assets.length == 0) {
            return new String[0];
        }

        List<String> copied = new ArrayList<>();
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw new IOException("Cannot create local QNN hexagon dir: " + outputDir.getAbsolutePath());
        }

        for (String assetName : assets) {
            if (isBlank(assetName) || !assetName.endsWith("Skel.so")) {
                continue;
            }
            File localFile = new File(outputDir, assetName);
            copyAsset(assetManager, HEXAGON_ASSET_DIR + "/" + assetName, localFile);
            copied.add(assetName);
        }
        return copied.toArray(new String[0]);
    }

    private static void copyAsset(AssetManager assetManager, String assetPath, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create QNN hexagon asset dir: " + parent.getAbsolutePath());
        }

        try (InputStream input = assetManager.open(assetPath);
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) > 0) {
                output.write(buffer, 0, read);
            }
            output.flush();
        }
    }

    private static void setEnv(String name, String value) throws IOException {
        try {
            Os.setenv(name, value, true);
        } catch (ErrnoException error) {
            throw new IOException("Failed to set " + name + " for QNN HTP runtime.", error);
        }
    }

    private static void addEntry(Set<String> entries, String value) {
        if (!isBlank(value)) {
            entries.add(value.trim());
        }
    }

    private static boolean shouldPreloadLibrary(String fileName, int requestedHtpArch) {
        if (isBlank(fileName)) {
            return false;
        }
        return QNN_SYSTEM_LIBRARY.equals(fileName)
                || QNN_PREPARE_LIBRARY.equals(fileName)
                || matchesRequestedStubLibrary(fileName, requestedHtpArch);
    }

    private static boolean matchesRequestedStubLibrary(String fileName, int requestedHtpArch) {
        if (requestedHtpArch <= 0 || isBlank(fileName)) {
            return false;
        }
        return fileName.equals("libQnnHtpV" + requestedHtpArch + "Stub.so");
    }

    private static int companionLibraryPriority(String fileName) {
        if (QNN_SYSTEM_LIBRARY.equals(fileName)) {
            return 0;
        }
        if (QNN_PREPARE_LIBRARY.equals(fileName)) {
            return 1;
        }
        return 2;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
