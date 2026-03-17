package com.navis.bkacs.postprocess.storage;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

public class PunctuationModelPathResolver {
    private static final String STAMP_FILE_NAME = ".asset_stamp";
    private static final String TAG = "PuncModelResolver";

    private final Context context;
    private final PostProcessConfig.ModelConfig modelConfig;

    public PunctuationModelPathResolver(Context context, PostProcessConfig.ModelConfig modelConfig) {
        this.context = context.getApplicationContext();
        this.modelConfig = modelConfig;
    }

    public ResolvedModelPaths resolveModelPaths() throws IOException {
        if (modelConfig == null) {
            throw new IOException("Punctuation model config is missing");
        }

        File localDir = new File(context.getFilesDir(), modelConfig.localModelSubdir);
        if (!localDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            localDir.mkdirs();
        }

        synchronizeAssetCache(localDir);

        File modelFile = new File(localDir, modelConfig.modelFileName);
        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.modelFileName), modelFile);

        String tokenizerPath = copyOptionalFile(localDir, modelConfig.tokenizerFileName);
        String dictionaryPath = copyOptionalFile(localDir, modelConfig.dictionaryFileName);
        String configPath = copyOptionalFile(localDir, modelConfig.configFileName);
        String tokenizerConfigPath = copyOptionalFile(localDir, modelConfig.tokenizerConfigFileName);
        String specialTokensMapPath = copyOptionalFile(localDir, modelConfig.specialTokensMapFileName);
        String generationConfigPath = copyOptionalFile(localDir, modelConfig.generationConfigFileName);

        return new ResolvedModelPaths(
                modelFile.getAbsolutePath(),
                tokenizerPath,
                dictionaryPath,
                configPath,
                tokenizerConfigPath,
                specialTokensMapPath,
                generationConfigPath
        );
    }

    private String copyOptionalFile(File localDir, String fileName) throws IOException {
        if (fileName == null || fileName.isEmpty()) {
            return null;
        }
        File file = new File(localDir, fileName);
        try {
            ensureCopied(buildAssetPath(modelConfig.assetsModelDir, fileName), file);
            return file.getAbsolutePath();
        } catch (IOException e) {
            Log.w(TAG, "Optional punctuation asset missing: " + fileName, e);
            return null;
        }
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
        File parent = localPath.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        if (localPath.exists()) {
            return;
        }
        Log.i(TAG, "Copying asset " + assetPath + " to " + localPath.getAbsolutePath());
        try (InputStream input = context.getAssets().open(assetPath);
             OutputStream output = java.nio.file.Files.newOutputStream(localPath.toPath())) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = input.read(buf)) > 0) {
                output.write(buf, 0, read);
            }
            output.flush();
        } catch (IOException e) {
            Log.e(TAG, "Failed copying asset " + assetPath + " to " + localPath.getAbsolutePath(), e);
            throw e;
        } catch (Throwable t) {
            Log.e(TAG, "Unexpected failure copying asset " + assetPath + " to " + localPath.getAbsolutePath(), t);
            throw new IOException("Unexpected failure copying asset " + assetPath + " to " + localPath.getAbsolutePath(), t);
        }
    }

    public static String buildAssetPath(String assetsModelDir, String fileName) {
        return assetsModelDir + "/" + fileName;
    }

    public static String buildInstallStamp(long packageLastUpdateTime, PostProcessConfig.ModelConfig modelConfig) {
        return packageLastUpdateTime
                + "|"
                + modelConfig.modelName
                + "|"
                + modelConfig.assetsModelDir
                + "|"
                + modelConfig.modelFileName
                + "|"
                + modelConfig.tokenizerFileName
                + "|"
                + modelConfig.configFileName;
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
        public final String modelPath;
        public final String tokenizerPath;
        public final String dictionaryPath;
        public final String configPath;
        public final String tokenizerConfigPath;
        public final String specialTokensMapPath;
        public final String generationConfigPath;

        public ResolvedModelPaths(String modelPath,
                                  String tokenizerPath,
                                  String dictionaryPath,
                                  String configPath,
                                  String tokenizerConfigPath,
                                  String specialTokensMapPath,
                                  String generationConfigPath) {
            this.modelPath = modelPath;
            this.tokenizerPath = tokenizerPath;
            this.dictionaryPath = dictionaryPath;
            this.configPath = configPath;
            this.tokenizerConfigPath = tokenizerConfigPath;
            this.specialTokensMapPath = specialTokensMapPath;
            this.generationConfigPath = generationConfigPath;
        }
    }
}
