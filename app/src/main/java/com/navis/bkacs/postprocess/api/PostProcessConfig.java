package com.navis.bkacs.postprocess.api;

public class PostProcessConfig {
    public final boolean enabled;
    public final int windowTokenCount;
    public final ModelConfig model;

    public PostProcessConfig() {
        this(true, 24, new ModelConfig());
    }

    public PostProcessConfig(boolean enabled, int windowTokenCount, ModelConfig model) {
        this.enabled = enabled;
        this.windowTokenCount = windowTokenCount;
        this.model = model == null ? new ModelConfig() : model;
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
                    "models/punctuation/vpcd",
                    "bundle_manifest.json",
                    "models/punctuation/vpcd",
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
