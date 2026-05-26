package com.navis.bkacs.modelbundle;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.navis.bkacs.runtime.QnnRuntimeBootstrap;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ModelBundleAssetResolver {
    private static final String STAMP_FILE_NAME = ".asset_stamp";

    interface AssetOpener {
        InputStream open(String assetPath) throws Exception;
    }

    interface PackageLastUpdateTimeProvider {
        long get() throws Exception;
    }

    private final ModelBundleConfig config;
    private final AssetOpener assetOpener;
    private final File filesDir;
    private final PackageLastUpdateTimeProvider packageLastUpdateTimeProvider;

    public ModelBundleAssetResolver(Context context, ModelBundleConfig config) {
        Context appContext = context == null ? null : context.getApplicationContext();
        QnnRuntimeBootstrap.registerContext(appContext);
        this.config = config;
        this.assetOpener = assetPath -> {
            if (appContext == null) {
                throw new IOException("Android context is required to open bundle assets");
            }
            return appContext.getAssets().open(assetPath);
        };
        this.filesDir = appContext == null ? null : appContext.getFilesDir();
        this.packageLastUpdateTimeProvider = () -> resolvePackageLastUpdateTime(appContext);
    }

    ModelBundleAssetResolver(
            ModelBundleConfig config,
            AssetOpener assetOpener,
            File filesDir,
            PackageLastUpdateTimeProvider packageLastUpdateTimeProvider
    ) {
        this.config = config;
        this.assetOpener = assetOpener;
        this.filesDir = filesDir;
        this.packageLastUpdateTimeProvider = packageLastUpdateTimeProvider;
    }

    public ModelBundlePaths resolve() throws Exception {
        if (config == null) {
            throw new IOException("Model bundle config is missing");
        }
        if (filesDir == null) {
            throw new IOException("Bundle filesDir is missing");
        }

        File localDir = new File(filesDir, config.localModelSubdir);
        if (!localDir.exists() && !localDir.mkdirs()) {
            throw new IOException("Cannot create local bundle dir: " + localDir.getAbsolutePath());
        }

        synchronizeAssetCache(localDir);

        File manifestFile = new File(localDir, config.bundleManifestFileName);
        ensureCopied(buildAssetPath(config.assetsBundleDir, config.bundleManifestFileName), manifestFile);
        ModelBundleManifest manifest = ModelBundleManifest.fromPath(manifestFile.getAbsolutePath());

        Map<String, String> artifactPaths = new LinkedHashMap<>();
        for (Map.Entry<String, String> artifactEntry : manifest.artifacts.entrySet()) {
            String fileName = artifactEntry.getValue();
            File localFile = new File(localDir, fileName);
            ensureCopied(buildAssetPath(config.assetsBundleDir, fileName), localFile);
            artifactPaths.put(artifactEntry.getKey(), localFile.getAbsolutePath());
        }
        copyOptionalModelExternalData(localDir, manifest, artifactPaths);

        AiHubIoContract aiHubIoContract = AiHubIoContract.fromOptionalPath(artifactPaths.get("io_contract"));
        return new ModelBundlePaths(localDir, manifestFile.getAbsolutePath(), manifest, artifactPaths, aiHubIoContract);
    }

    private void synchronizeAssetCache(File localDir) throws Exception {
        String expectedStamp = buildInstallStamp(packageLastUpdateTimeProvider.get(), config);
        File stampFile = new File(localDir, STAMP_FILE_NAME);
        String cachedStamp = readStamp(stampFile);
        if (expectedStamp.equals(cachedStamp)) {
            return;
        }

        clearDirectory(localDir);
        writeStamp(stampFile, expectedStamp);
    }

    private void ensureCopied(String assetPath, File localPath) throws Exception {
        File parent = localPath.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create bundle dir: " + parent.getAbsolutePath());
        }
        if (localPath.exists()) {
            return;
        }

        try (InputStream input = assetOpener.open(assetPath);
             FileOutputStream output = new FileOutputStream(localPath)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) > 0) {
                output.write(buffer, 0, read);
            }
            output.flush();
        }
    }

    private void copyOptionalModelExternalData(
            File localDir,
            ModelBundleManifest manifest,
            Map<String, String> artifactPaths
    ) throws Exception {
        if (manifest == null || artifactPaths == null || artifactPaths.containsKey("model_external_data")) {
            return;
        }
        String modelFileName = manifest.findArtifact("model");
        if (modelFileName == null || modelFileName.trim().isEmpty()) {
            return;
        }

        String sidecarFileName = modelFileName + ".data";
        File localSidecar = new File(localDir, sidecarFileName);
        boolean copied = ensureCopiedIfExists(
                buildAssetPath(config.assetsBundleDir, sidecarFileName),
                localSidecar
        );
        if (copied) {
            artifactPaths.put("model_external_data", localSidecar.getAbsolutePath());
        }
    }

    private boolean ensureCopiedIfExists(String assetPath, File localPath) throws Exception {
        File parent = localPath.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create bundle dir: " + parent.getAbsolutePath());
        }
        if (localPath.exists()) {
            return true;
        }

        try (InputStream input = assetOpener.open(assetPath);
             FileOutputStream output = new FileOutputStream(localPath)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) > 0) {
                output.write(buffer, 0, read);
            }
            output.flush();
            return true;
        } catch (Exception error) {
            if (isMissingAsset(error)) {
                return false;
            }
            throw error;
        }
    }

    private static boolean isMissingAsset(Exception error) {
        if (error instanceof FileNotFoundException) {
            return true;
        }
        Throwable cause = error.getCause();
        if (cause instanceof FileNotFoundException) {
            return true;
        }
        String message = error.getMessage();
        if (message == null) {
            return false;
        }
        String normalized = message.toLowerCase();
        return normalized.contains("not found")
                || normalized.contains("no such file")
                || normalized.contains("couldn't open asset");
    }

    public static String buildAssetPath(String assetsBundleDir, String fileName) {
        return assetsBundleDir + "/" + fileName;
    }

    public static String buildInstallStamp(long packageLastUpdateTime, ModelBundleConfig config) {
        return packageLastUpdateTime
                + "|"
                + config.modelName
                + "|"
                + config.assetsBundleDir
                + "|"
                + config.bundleManifestFileName
                + "|"
                + config.localModelSubdir;
    }

    private static long resolvePackageLastUpdateTime(Context context) {
        if (context == null) {
            return 0L;
        }
        try {
            PackageManager packageManager = context.getPackageManager();
            PackageInfo packageInfo = packageManager.getPackageInfo(context.getPackageName(), 0);
            return packageInfo.lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            return 0L;
        }
    }

    private static void clearDirectory(File directory) {
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            deleteRecursively(child);
        }
    }

    private static void deleteRecursively(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static String readStamp(File stampFile) throws IOException {
        if (!stampFile.exists()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(stampFile), StandardCharsets.UTF_8))) {
            return reader.readLine();
        }
    }

    private static void writeStamp(File stampFile, String stamp) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(stampFile), StandardCharsets.UTF_8))) {
            writer.write(stamp);
        }
    }
}
