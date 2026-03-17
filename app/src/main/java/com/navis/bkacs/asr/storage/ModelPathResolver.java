package com.navis.bkacs.asr.storage;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.navis.bkacs.asr.api.AsrConfig;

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

    public ModelPathResolver(Context context, AsrConfig.ModelConfig modelConfig) {
        this.context = context.getApplicationContext();
        this.modelConfig = modelConfig;
    }

    public ResolvedModelPaths resolveModelPaths() throws IOException {
        File localDir = new File(context.getFilesDir(), modelConfig.localModelSubdir);
        if (!localDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            localDir.mkdirs();
        }

        synchronizeAssetCache(localDir);

        File encoder = new File(localDir, modelConfig.encoderFileName);
        File decoder = new File(localDir, modelConfig.decoderFileName);
        File joiner = new File(localDir, modelConfig.joinerFileName);

        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.encoderFileName), encoder);
        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.decoderFileName), decoder);
        ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.joinerFileName), joiner);

        String bpePath = null;
        if (modelConfig.bpeFileName != null && !modelConfig.bpeFileName.isEmpty()) {
            File bpe = new File(localDir, modelConfig.bpeFileName);
            ensureCopied(buildAssetPath(modelConfig.assetsModelDir, modelConfig.bpeFileName), bpe);
            bpePath = bpe.getAbsolutePath();
        }

        return new ResolvedModelPaths(
                encoder.getAbsolutePath(),
                decoder.getAbsolutePath(),
                joiner.getAbsolutePath(),
                bpePath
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
                + modelConfig.bpeFileName;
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
        public final String encoderPath;
        public final String decoderPath;
        public final String joinerPath;
        public final String bpePath;

        public ResolvedModelPaths(String encoderPath, String decoderPath, String joinerPath, String bpePath) {
            this.encoderPath = encoderPath;
            this.decoderPath = decoderPath;
            this.joinerPath = joinerPath;
            this.bpePath = bpePath;
        }
    }
}
