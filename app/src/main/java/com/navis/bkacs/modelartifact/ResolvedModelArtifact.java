package com.navis.bkacs.modelartifact;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Local checksummed component paths for one selected canonical artifact. */
public final class ResolvedModelArtifact {
    public final ModelArtifactDescriptor descriptor;
    public final ModelArtifactManifest manifest;
    public final Map<String, File> componentFiles;

    /**
     * Creates one immutable resolved artifact.
     *
     * @param descriptor selected model-index entry
     * @param manifest matching manifest-v2 inventory
     * @param componentFiles local files keyed by component role
     */
    public ResolvedModelArtifact(
            ModelArtifactDescriptor descriptor,
            ModelArtifactManifest manifest,
            Map<String, File> componentFiles
    ) {
        this.descriptor = descriptor;
        this.manifest = manifest;
        this.componentFiles = Collections.unmodifiableMap(new LinkedHashMap<>(componentFiles));
    }

    /**
     * Requires one local component path by manifest role.
     *
     * @param role component role
     * @return existing local component file
     */
    public File requireComponent(String role) {
        File file = componentFiles.get(role);
        if (file == null) {
            throw new IllegalArgumentException("Missing resolved component role: " + role);
        }
        return file;
    }
}
