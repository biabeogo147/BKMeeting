package com.navis.bkacs.postprocess.storage;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.bundle.PunctuationBundleAssetResolver;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

public class PunctuationModelPathResolver {
    private static final String STAMP_FILE_NAME = ".asset_stamp";

    private final Context context;
    private final PostProcessConfig.ModelConfig modelConfig;

    public PunctuationModelPathResolver(Context context, PostProcessConfig.ModelConfig modelConfig) {
        this.context = context.getApplicationContext();
        this.modelConfig = modelConfig;
    }

    public ResolvedModelPaths resolveModelPaths() throws Exception {
        if (modelConfig == null) {
            throw new IOException("Punctuation model config is missing");
        }

        File localDir = new File(context.getFilesDir(), modelConfig.localModelSubdir);
        if (!localDir.exists() && !localDir.mkdirs()) {
            throw new IOException("Cannot create punctuation local dir: " + localDir.getAbsolutePath());
        }

        synchronizeAssetCache(localDir);

        PunctuationBundleAssetResolver.ResolvedBundlePaths bundlePaths =
                new PunctuationBundleAssetResolver(context, modelConfig).resolveBundlePaths(localDir);

        return new ResolvedModelPaths(
                bundlePaths.manifestPath,
                bundlePaths.modelPath,
                bundlePaths.tokenizerEncodePath,
                bundlePaths.tokenizerDecodePath,
                bundlePaths.tokenizerToModelIdMapPath,
                bundlePaths.modelToTokenizerIdMapPath
        );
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

    public static String buildInstallStamp(long packageLastUpdateTime, PostProcessConfig.ModelConfig modelConfig) {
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
        public final String modelPath;
        public final String tokenizerEncodePath;
        public final String tokenizerDecodePath;
        public final String tokenizerToModelIdMapPath;
        public final String modelToTokenizerIdMapPath;

        public ResolvedModelPaths(
                String bundleManifestPath,
                String modelPath,
                String tokenizerEncodePath,
                String tokenizerDecodePath,
                String tokenizerToModelIdMapPath,
                String modelToTokenizerIdMapPath
        ) {
            this.bundleManifestPath = bundleManifestPath;
            this.modelPath = modelPath;
            this.tokenizerEncodePath = tokenizerEncodePath;
            this.tokenizerDecodePath = tokenizerDecodePath;
            this.tokenizerToModelIdMapPath = tokenizerToModelIdMapPath;
            this.modelToTokenizerIdMapPath = modelToTokenizerIdMapPath;
        }
    }
}
