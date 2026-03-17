package com.navis.bkacs.model.runtime;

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

    public ResolvedModelPaths resolveModelPaths() throws IOException {
        File localDir = new File(context.getFilesDir(), modelConfig.localModelSubdir);
        if (!localDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            localDir.mkdirs();
        }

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
