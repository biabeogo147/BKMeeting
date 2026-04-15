package com.navis.bkacs.asr.storage;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelbundle.ModelBundleAssetResolver;
import com.navis.bkacs.modelbundle.ModelBundleConfig;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.modelbundle.ModelBundlePaths;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

public class ModelPathResolver {
    private static final String STAMP_FILE_NAME = ".asset_stamp";

    private final Context context;
    private final AsrConfig.ModelConfig modelConfig;
    private final BundleResolver bundleResolver;

    public ModelPathResolver(Context context, AsrConfig.ModelConfig modelConfig) {
        this(context == null ? null : context.getApplicationContext(), modelConfig, createBundleResolver(context, modelConfig));
    }

    ModelPathResolver(Context context, AsrConfig.ModelConfig modelConfig, BundleResolver bundleResolver) {
        this.context = context;
        this.modelConfig = modelConfig;
        this.bundleResolver = bundleResolver;
    }

    public ResolvedModelPaths resolveModelPaths() throws IOException {
        if (modelConfig == null) {
            throw new IOException("ASR model config is missing");
        }
        if (modelConfig.isBundleBacked()) {
            if (bundleResolver == null) {
                throw new IOException("ASR bundle resolver is missing");
            }
            try {
                return ResolvedModelPaths.fromBundlePaths(bundleResolver.resolve());
            } catch (IOException error) {
                throw error;
            } catch (Exception error) {
                throw new IOException("Failed to resolve ASR model bundle", error);
            }
        }
        if (!modelConfig.isLegacyAssetBacked()) {
            throw new IOException("ASR model config does not declare a supported asset source");
        }

        File localDir = new File(context.getFilesDir(), modelConfig.localModelSubdir);
        if (!localDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            localDir.mkdirs();
        }

        synchronizeAssetCache(localDir);

        File encoder = new File(localDir, modelConfig.encoderFileName);
        File decoder = new File(localDir, modelConfig.decoderFileName);
        File joiner = new File(localDir, modelConfig.joinerFileName);
        File tokens = new File(localDir, modelConfig.tokensFileName);

        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.encoderFileName), encoder);
        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.decoderFileName), decoder);
        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.joinerFileName), joiner);
        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.tokensFileName), tokens);

        return new ResolvedModelPaths(
                null,
                null,
                encoder.getAbsolutePath(),
                decoder.getAbsolutePath(),
                joiner.getAbsolutePath(),
                tokens.getAbsolutePath()
        );
    }

    private static BundleResolver createBundleResolver(Context context, AsrConfig.ModelConfig modelConfig) {
        Context appContext = context == null ? null : context.getApplicationContext();
        if (appContext == null || modelConfig == null || !modelConfig.isBundleBacked()) {
            return null;
        }

        ModelBundleConfig bundleConfig = new ModelBundleConfig(
                modelConfig.modelName,
                modelConfig.assetsBundleDir,
                modelConfig.bundleManifestFileName,
                modelConfig.localModelSubdir
        );
        ModelBundleAssetResolver assetResolver = new ModelBundleAssetResolver(appContext, bundleConfig);
        return assetResolver::resolve;
    }

    private void synchronizeAssetCache(File localDir) throws IOException {
        String expectedStamp = buildInstallStamp(resolvePackageLastUpdateTime(context), modelConfig);
        File stampFile = new File(localDir, STAMP_FILE_NAME);
        String cachedStamp = readStamp(stampFile);
        if (expectedStamp.equals(cachedStamp)) {
            return;
        }

        clearDirectory(localDir);
        writeStamp(stampFile, expectedStamp);
    }

    private void ensureCopied(String assetPath, File localPath) throws IOException {
        if (localPath.exists()) {
            return;
        }
        try (InputStream input = context.getAssets().open(assetPath);
             OutputStream output = java.nio.file.Files.newOutputStream(localPath.toPath())) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = input.read(buf)) > 0) {
                output.write(buf, 0, read);
            }
        }
    }

    public static String buildAssetPath(String assetsModelDir, String fileName) {
        return assetsModelDir + "/" + fileName;
    }

    public static String buildInstallStamp(long packageLastUpdateTime, AsrConfig.ModelConfig modelConfig) {
        if (modelConfig == null) {
            return String.valueOf(packageLastUpdateTime);
        }
        if (modelConfig.isBundleBacked()) {
            return packageLastUpdateTime
                    + "|"
                    + modelConfig.modelName
                    + "|"
                    + modelConfig.assetsBundleDir
                    + "|"
                    + modelConfig.bundleManifestFileName
                    + "|"
                    + modelConfig.localModelSubdir;
        }
        return packageLastUpdateTime
                + "|"
                + modelConfig.modelName
                + "|"
                + modelConfig.assetsModelDir
                + "|"
                + modelConfig.encoderFileName
                + "|"
                + modelConfig.decoderFileName
                + "|"
                + modelConfig.joinerFileName
                + "|"
                + modelConfig.tokensFileName;
    }

    private static long resolvePackageLastUpdateTime(Context context) {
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

    public static final class ResolvedModelPaths {
        public final String bundleManifestPath;
        public final ModelBundleManifest bundleManifest;
        public final String encoderPath;
        public final String decoderPath;
        public final String joinerPath;
        public final String tokensPath;

        public ResolvedModelPaths(
                String bundleManifestPath,
                ModelBundleManifest bundleManifest,
                String encoderPath,
                String decoderPath,
                String joinerPath,
                String tokensPath
        ) {
            this.bundleManifestPath = bundleManifestPath;
            this.bundleManifest = bundleManifest;
            this.encoderPath = encoderPath;
            this.decoderPath = decoderPath;
            this.joinerPath = joinerPath;
            this.tokensPath = tokensPath;
        }

        static ResolvedModelPaths fromBundlePaths(ModelBundlePaths bundlePaths) {
            if (bundlePaths == null) {
                throw new IllegalArgumentException("Resolved bundle paths are missing");
            }
            return new ResolvedModelPaths(
                    bundlePaths.manifestPath,
                    bundlePaths.manifest,
                    bundlePaths.requireArtifactPath("encoder"),
                    bundlePaths.requireArtifactPath("decoder"),
                    bundlePaths.requireArtifactPath("joiner"),
                    bundlePaths.requireArtifactPath("tokens")
            );
        }
    }

    interface BundleResolver {
        ModelBundlePaths resolve() throws Exception;
    }
}
