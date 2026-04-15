package com.navis.bkacs.modelbundle;

public final class ModelBundleConfig {
    public final String modelName;
    public final String assetsBundleDir;
    public final String bundleManifestFileName;
    public final String localModelSubdir;

    public ModelBundleConfig(
            String modelName,
            String assetsBundleDir,
            String bundleManifestFileName,
            String localModelSubdir
    ) {
        this.modelName = modelName;
        this.assetsBundleDir = assetsBundleDir;
        this.bundleManifestFileName = bundleManifestFileName;
        this.localModelSubdir = localModelSubdir;
    }
}
