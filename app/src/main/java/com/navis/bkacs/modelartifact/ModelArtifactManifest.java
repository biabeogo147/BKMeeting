package com.navis.bkacs.modelartifact;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Manifest-v2 component inventory used by every Android runtime surface. */
public final class ModelArtifactManifest {
    public static final int SCHEMA_VERSION = 2;
    public final String artifactId;
    public final Map<String, ModelArtifactComponent> components;
    public final AiHubIoContract ioContract;
    public final int fixedEncoderFrames;
    public final int padTokenId;
    public final int eosTokenId;
    public final int decoderStartTokenId;
    public final int maxSourceLength;
    public final String inputTextCase;

    private ModelArtifactManifest(
            String artifactId,
            Map<String, ModelArtifactComponent> components,
            AiHubIoContract ioContract,
            int fixedEncoderFrames,
            int padTokenId,
            int eosTokenId,
            int decoderStartTokenId,
            int maxSourceLength,
            String inputTextCase
    ) {
        this.artifactId = artifactId;
        this.components = Collections.unmodifiableMap(new LinkedHashMap<>(components));
        this.ioContract = ioContract == null ? AiHubIoContract.none() : ioContract;
        this.fixedEncoderFrames = fixedEncoderFrames;
        this.padTokenId = padTokenId;
        this.eosTokenId = eosTokenId;
        this.decoderStartTokenId = decoderStartTokenId;
        this.maxSourceLength = maxSourceLength;
        this.inputTextCase = inputTextCase == null ? "" : inputTextCase;
    }

    /**
     * Parses a manifest-v2 document and rejects ambiguous component roles.
     *
     * @param json serialized artifact manifest
     * @return validated immutable manifest
     */
    public static ModelArtifactManifest fromJson(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (root.get("schema_version").getAsInt() != SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported artifact manifest schema");
        }
        String artifactId = root.get("artifact_id").getAsString();
        if (artifactId == null || artifactId.trim().isEmpty()) {
            throw new IllegalArgumentException("artifact_id must be non-empty");
        }
        JsonArray rows = root.getAsJsonArray("components");
        if (rows == null || rows.isEmpty()) {
            throw new IllegalArgumentException("manifest components must be non-empty");
        }
        Map<String, ModelArtifactComponent> components = new LinkedHashMap<>();
        for (JsonElement element : rows) {
            JsonObject row = element.getAsJsonObject();
            ModelArtifactComponent component = new ModelArtifactComponent(
                    row.get("role").getAsString(),
                    row.get("file").getAsString(),
                    row.get("format").getAsString(),
                    row.get("precision").getAsString(),
                    row.get("quantization_engine").getAsString(),
                    row.get("quantization_scope").getAsString(),
                    row.get("execution_target").getAsString(),
                    row.get("checksum").getAsString()
            );
            if (components.put(component.role, component) != null) {
                throw new IllegalArgumentException(
                        "manifest contains duplicate component role: " + component.role
                );
            }
        }
        JsonObject runtimeMetadata = root.getAsJsonObject("runtime_metadata");
        JsonObject ioContract = runtimeMetadata == null
                ? null
                : runtimeMetadata.getAsJsonObject("io_contract");
        return new ModelArtifactManifest(
                artifactId,
                components,
                ioContract == null
                        ? AiHubIoContract.none()
                        : AiHubIoContract.fromJson(ioContract.toString()),
                optionalInt(runtimeMetadata, "fixed_encoder_frames", -1),
                optionalInt(runtimeMetadata, "pad_token_id", 1),
                optionalInt(runtimeMetadata, "eos_token_id", 2),
                optionalInt(runtimeMetadata, "decoder_start_token_id", 2),
                optionalInt(runtimeMetadata, "max_source_length", 384),
                optionalString(runtimeMetadata, "input_text_case", "lower")
        );
    }

    /**
     * Requires a component by its manifest role.
     *
     * @param role runtime component role
     * @return matching component
     */
    public ModelArtifactComponent requireComponent(String role) {
        ModelArtifactComponent component = components.get(role);
        if (component == null) {
            throw new IllegalArgumentException("Missing required component role: " + role);
        }
        return component;
    }

    private static int optionalInt(JsonObject object, String key, int fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        return object.get(key).getAsInt();
    }

    private static String optionalString(
            JsonObject object,
            String key,
            String fallback
    ) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        return object.get(key).getAsString();
    }
}
