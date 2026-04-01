package com.navis.bkacs.postprocess.bundle;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class PunctuationBundleAssetResolver {
    private static final String TAG = "PuncBundleResolver";

    private final Context context;
    private final PostProcessConfig.ModelConfig modelConfig;

    public PunctuationBundleAssetResolver(Context context, PostProcessConfig.ModelConfig modelConfig) {
        this.context = context.getApplicationContext();
        this.modelConfig = modelConfig;
    }

    public ResolvedBundlePaths resolveBundlePaths(File localDir) throws Exception {
        if (modelConfig == null) {
            throw new IOException("Punctuation bundle config is missing");
        }
        if (!localDir.exists() && !localDir.mkdirs()) {
            throw new IOException("Cannot create local punctuation bundle dir: " + localDir.getAbsolutePath());
        }

        File manifestFile = new File(localDir, modelConfig.bundleManifestFileName);
        ensureCopied(buildAssetPath(modelConfig.assetsBundleDir, modelConfig.bundleManifestFileName), manifestFile);
        PunctuationBundleManifest manifest = PunctuationBundleManifest.fromPath(manifestFile.getAbsolutePath());

        File modelFile = copyRequiredFile(localDir, manifest.modelFile);
        File tokenizerEncodeFile = copyRequiredFile(localDir, manifest.tokenizerEncodeFile);
        File tokenizerDecodeFile = copyRequiredFile(localDir, manifest.tokenizerDecodeFile);
        File tokenizerToModelIdMapFile = copyRequiredFile(localDir, manifest.tokenizerToModelIdMapFile);
        File modelToTokenizerIdMapFile = copyRequiredFile(localDir, manifest.modelToTokenizerIdMapFile);

        return new ResolvedBundlePaths(
                manifestFile.getAbsolutePath(),
                modelFile.getAbsolutePath(),
                tokenizerEncodeFile.getAbsolutePath(),
                tokenizerDecodeFile.getAbsolutePath(),
                tokenizerToModelIdMapFile.getAbsolutePath(),
                modelToTokenizerIdMapFile.getAbsolutePath()
        );
    }

    private File copyRequiredFile(File localDir, String fileName) throws IOException {
        File localFile = new File(localDir, fileName);
        ensureCopied(buildAssetPath(modelConfig.assetsBundleDir, fileName), localFile);
        return localFile;
    }

    private void ensureCopied(String assetPath, File localPath) throws IOException {
        File parent = localPath.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create dir for punctuation asset: " + parent.getAbsolutePath());
        }
        if (localPath.exists()) {
            return;
        }

        AssetManager assetManager = context.getAssets();
        Log.i(TAG, "Copying punctuation asset " + assetPath + " to " + localPath.getAbsolutePath());
        try (InputStream input = assetManager.open(assetPath);
             OutputStream output = new FileOutputStream(localPath)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) > 0) {
                output.write(buffer, 0, read);
            }
            output.flush();
        }
    }

    public static String buildAssetPath(String assetsBundleDir, String fileName) {
        return assetsBundleDir + "/" + fileName;
    }

    public static final class ResolvedBundlePaths {
        public final String manifestPath;
        public final String modelPath;
        public final String tokenizerEncodePath;
        public final String tokenizerDecodePath;
        public final String tokenizerToModelIdMapPath;
        public final String modelToTokenizerIdMapPath;

        public ResolvedBundlePaths(
                String manifestPath,
                String modelPath,
                String tokenizerEncodePath,
                String tokenizerDecodePath,
                String tokenizerToModelIdMapPath,
                String modelToTokenizerIdMapPath
        ) {
            this.manifestPath = manifestPath;
            this.modelPath = modelPath;
            this.tokenizerEncodePath = tokenizerEncodePath;
            this.tokenizerDecodePath = tokenizerDecodePath;
            this.tokenizerToModelIdMapPath = tokenizerToModelIdMapPath;
            this.modelToTokenizerIdMapPath = modelToTokenizerIdMapPath;
        }
    }
}
