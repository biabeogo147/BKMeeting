package com.navis.bkacs.modelartifact;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Manifest-v2 repository index shared by the main app and benchmark. */
public final class ModelArtifactIndex {
    public static final int SCHEMA_VERSION = 1;
    public final List<ModelArtifactDescriptor> artifacts;

    private ModelArtifactIndex(List<ModelArtifactDescriptor> artifacts) {
        this.artifacts = Collections.unmodifiableList(new ArrayList<>(artifacts));
    }

    /**
     * Parses and validates a canonical model-index document.
     *
     * @param json serialized model-index JSON
     * @return validated immutable index
     */
    public static ModelArtifactIndex fromJson(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (root.get("schema_version").getAsInt() != SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported model-index schema");
        }
        JsonArray rows = root.getAsJsonArray("artifacts");
        if (rows == null || rows.isEmpty()) {
            throw new IllegalArgumentException("model-index artifacts must be non-empty");
        }
        List<ModelArtifactDescriptor> artifacts = new ArrayList<>();
        Set<String> identities = new LinkedHashSet<>();
        for (JsonElement element : rows) {
            JsonObject row = element.getAsJsonObject();
            Set<String> buildSurfaces = new LinkedHashSet<>();
            for (JsonElement surface : row.getAsJsonArray("build_surfaces")) {
                buildSurfaces.add(surface.getAsString());
            }
            ModelArtifactDescriptor descriptor = new ModelArtifactDescriptor(
                    row.get("model").getAsString(),
                    row.get("configuration").getAsString(),
                    row.get("artifact_id").getAsString(),
                    row.get("manifest").getAsString(),
                    row.get("representation").getAsString(),
                    row.get("execution_target").getAsString(),
                    buildSurfaces
            );
            if (!identities.add(descriptor.artifactId)) {
                throw new IllegalArgumentException(
                        "model-index contains duplicate artifact identity: " + descriptor.artifactId
                );
            }
            artifacts.add(descriptor);
        }
        return new ModelArtifactIndex(artifacts);
    }

    /**
     * Finds one descriptor by model, configuration, and execution target.
     *
     * @param model canonical model family
     * @param configuration canonical technical configuration
     * @param executionTarget required execution target
     * @return matching descriptor or null
     */
    public ModelArtifactDescriptor find(
            String model,
            String configuration,
            String executionTarget
    ) {
        for (ModelArtifactDescriptor artifact : artifacts) {
            if (artifact.model.equals(model)
                    && artifact.configuration.equals(configuration)
                    && artifact.executionTarget.equals(executionTarget)) {
                return artifact;
            }
        }
        return null;
    }

    /**
     * Finds one descriptor by model and technical configuration.
     *
     * @param model canonical model family
     * @param configuration canonical technical configuration
     * @return unique matching descriptor or null
     */
    public ModelArtifactDescriptor find(String model, String configuration) {
        ModelArtifactDescriptor match = null;
        for (ModelArtifactDescriptor artifact : artifacts) {
            if (artifact.model.equals(model)
                    && artifact.configuration.equals(configuration)) {
                if (match != null) {
                    throw new IllegalStateException(
                            "Model index contains ambiguous model configuration"
                    );
                }
                match = artifact;
            }
        }
        return match;
    }
}
