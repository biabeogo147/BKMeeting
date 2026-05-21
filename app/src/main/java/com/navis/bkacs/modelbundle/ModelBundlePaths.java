package com.navis.bkacs.modelbundle;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ModelBundlePaths {
    public final File localBundleDir;
    public final String manifestPath;
    public final ModelBundleManifest manifest;
    public final AiHubIoContract aiHubIoContract;
    private final Map<String, String> artifactPaths;

    public ModelBundlePaths(
            File localBundleDir,
            String manifestPath,
            ModelBundleManifest manifest,
            Map<String, String> artifactPaths
    ) {
        this(localBundleDir, manifestPath, manifest, artifactPaths, AiHubIoContract.none());
    }

    public ModelBundlePaths(
            File localBundleDir,
            String manifestPath,
            ModelBundleManifest manifest,
            Map<String, String> artifactPaths,
            AiHubIoContract aiHubIoContract
    ) {
        this.localBundleDir = localBundleDir;
        this.manifestPath = manifestPath;
        this.manifest = manifest;
        this.aiHubIoContract = aiHubIoContract == null ? AiHubIoContract.none() : aiHubIoContract;
        this.artifactPaths = Collections.unmodifiableMap(new LinkedHashMap<>(artifactPaths));
    }

    public String findArtifactPath(String key) {
        return artifactPaths.get(key);
    }

    public String requireArtifactPath(String key) {
        String path = findArtifactPath(key);
        if (path == null || path.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required artifact path: " + key);
        }
        return path;
    }
}
