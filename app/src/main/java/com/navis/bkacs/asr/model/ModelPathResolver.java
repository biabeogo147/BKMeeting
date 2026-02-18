package com.navis.bkacs.asr.model;

import android.content.Context;

import com.navis.bkacs.asr.api.RecognizerConfig;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class ModelPathResolver {
    private final Context context;
    private final RecognizerConfig.ModelConfig modelConfig;

    public ModelPathResolver(Context context, RecognizerConfig.ModelConfig modelConfig) {
        this.context = context.getApplicationContext();
        this.modelConfig = modelConfig;
    }

    public String resolveModelPath() throws IOException {
        File localDir = new File(context.getFilesDir(), modelConfig.localModelSubdir);
        if (!localDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            localDir.mkdirs();
        }

        File localModel = new File(localDir, modelConfig.modelFileName);
        if (localModel.exists()) {
            return localModel.getAbsolutePath();
        }

        String assetPath = buildAssetPath(modelConfig);
        try (InputStream input = context.getAssets().open(assetPath);
             OutputStream output = java.nio.file.Files.newOutputStream(localModel.toPath())) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = input.read(buf)) > 0) {
                output.write(buf, 0, read);
            }
        }
        return localModel.getAbsolutePath();
    }

    public static String buildAssetPath(RecognizerConfig.ModelConfig config) {
        return config.assetsModelDir + "/" + config.modelFileName;
    }
}
