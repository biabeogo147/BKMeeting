package com.navis.bkacs.modelartifact;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Immutable model-index entry used by Android packaging and runtime selection. */
public final class ModelArtifactDescriptor {
    public final String model;
    public final String configuration;
    public final String artifactId;
    public final String manifestAssetPath;
    public final String representation;
    public final String executionTarget;
    public final Set<String> buildSurfaces;

    /**
     * Creates a validated canonical artifact descriptor.
     *
     * @param model canonical model family
     * @param configuration technical model configuration
     * @param artifactId canonical artifact identity
     * @param manifestAssetPath repository-relative manifest path
     * @param representation serialized runtime representation
     * @param executionTarget required execution target
     * @param buildSurfaces Android surfaces allowed to package the artifact
     */
    public ModelArtifactDescriptor(
            String model,
            String configuration,
            String artifactId,
            String manifestAssetPath,
            String representation,
            String executionTarget,
            Set<String> buildSurfaces
    ) {
        this.model = requireText(model, "model");
        this.configuration = requireText(configuration, "configuration");
        this.artifactId = requireText(artifactId, "artifact_id");
        if (!artifactId.startsWith(model + "__")) {
            throw new IllegalArgumentException("artifact_id does not match model");
        }
        this.manifestAssetPath = requireRelativePath(manifestAssetPath);
        this.representation = requireText(representation, "representation");
        this.executionTarget = requireText(executionTarget, "execution_target");
        if (buildSurfaces == null || buildSurfaces.isEmpty()) {
            throw new IllegalArgumentException("build_surfaces must be non-empty");
        }
        this.buildSurfaces = Collections.unmodifiableSet(new LinkedHashSet<>(buildSurfaces));
    }

    /**
     * Reports whether this artifact may be packaged for a build surface.
     *
     * @param buildSurface Gradle/runtime surface name
     * @return true when the index explicitly allows the surface
     */
    public boolean supportsBuildSurface(String buildSurface) {
        return buildSurface != null && buildSurfaces.contains(buildSurface);
    }

    private static String requireText(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(label + " must be non-empty");
        }
        return value.trim();
    }

    private static String requireRelativePath(String value) {
        String path = requireText(value, "manifest");
        if (path.startsWith("/")
                || path.startsWith("\\")
                || path.contains("\\")
                || path.contains(":")
                || path.equals("..")
                || path.startsWith("../")
                || path.contains("/../")) {
            throw new IllegalArgumentException("manifest must be a safe relative path");
        }
        return path;
    }
}
