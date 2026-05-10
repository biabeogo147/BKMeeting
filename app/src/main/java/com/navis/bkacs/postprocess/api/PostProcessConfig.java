package com.navis.bkacs.postprocess.api;

import com.navis.bkacs.runtime.RuntimeConfig;

public class PostProcessConfig {
    public final boolean enabled;
    public final int windowTokenCount;
    public final ModelConfig model;
    public final RuntimeConfig runtime;

    public PostProcessConfig() {
        this(true, 24, new ModelConfig(), new RuntimeConfig());
    }

    public PostProcessConfig(boolean enabled, int windowTokenCount, ModelConfig model) {
        this(enabled, windowTokenCount, model, new RuntimeConfig());
    }

    public PostProcessConfig(boolean enabled, int windowTokenCount, ModelConfig model, RuntimeConfig runtime) {
        this.enabled = enabled;
        this.windowTokenCount = windowTokenCount;
        this.model = model == null ? new ModelConfig() : model;
        this.runtime = runtime == null ? new RuntimeConfig() : runtime;
    }

    public static class ModelConfig {
        public final String modelName;
        public final String assetsBundleDir;
        public final String bundleManifestFileName;
        public final String localModelSubdir;
        public final boolean isRealtime;

        public ModelConfig() {
            this(
                    "tourmii/vietnamese-punc-cap-denorm-v1",
                    "models/punctuation/vpcd/vpcd_balanced",
                    "bundle_manifest.json",
                    "models/punctuation/vpcd/vpcd_balanced",
                    false
            );
        }

        public ModelConfig(
                String modelName,
                String assetsBundleDir,
                String bundleManifestFileName,
                String localModelSubdir
        ) {
            this(modelName, assetsBundleDir, bundleManifestFileName, localModelSubdir, false);
        }

        public ModelConfig(
                String modelName,
                String assetsBundleDir,
                String bundleManifestFileName,
                String localModelSubdir,
                boolean isRealtime
        ) {
            this.modelName = modelName;
            this.assetsBundleDir = assetsBundleDir;
            this.bundleManifestFileName = bundleManifestFileName;
            this.localModelSubdir = localModelSubdir;
            this.isRealtime = isRealtime;
        }
    }
}
