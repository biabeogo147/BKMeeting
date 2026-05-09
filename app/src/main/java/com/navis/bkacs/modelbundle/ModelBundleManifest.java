package com.navis.bkacs.modelbundle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ModelBundleManifest {
    public final int bundleVersion;
    public final String project;
    public final String modelFamily;
    public final String modelName;
    public final String modelVariant;
    public final String assetNamespace;
    public final String runtimeKind;
    public final Map<String, String> artifacts;
    public final Map<String, String> fixtures;
    private final JsonObject metadata;

    public ModelBundleManifest(
            int bundleVersion,
            String project,
            String modelFamily,
            String modelName,
            String modelVariant,
            String assetNamespace,
            String runtimeKind,
            Map<String, String> artifacts,
            Map<String, String> fixtures,
            JsonObject metadata
    ) {
        this.bundleVersion = bundleVersion;
        this.project = project;
        this.modelFamily = modelFamily;
        this.modelName = modelName;
        this.modelVariant = modelVariant;
        this.assetNamespace = assetNamespace;
        this.runtimeKind = runtimeKind;
        this.artifacts = Collections.unmodifiableMap(new LinkedHashMap<>(artifacts));
        this.fixtures = Collections.unmodifiableMap(new LinkedHashMap<>(fixtures));
        this.metadata = metadata == null ? new JsonObject() : metadata.deepCopy();
    }

    public static ModelBundleManifest fromJson(String json) throws Exception {
        JsonObject payload = ModelBundleJson.readObject(json);
        return new ModelBundleManifest(
                ModelBundleJson.requireInt(payload, "bundle_version"),
                ModelBundleJson.requireString(payload, "project"),
                ModelBundleJson.requireString(payload, "model_family"),
                ModelBundleJson.requireString(payload, "model_name"),
                ModelBundleJson.requireString(payload, "model_variant"),
                ModelBundleJson.requireString(payload, "asset_namespace"),
                ModelBundleJson.requireString(payload, "runtime_kind"),
                ModelBundleJson.readStringMap(payload, "artifacts"),
                ModelBundleJson.readOptionalStringMap(payload, "fixtures"),
                ModelBundleJson.readOptionalObject(payload, "metadata")
        );
    }

    public static ModelBundleManifest fromPath(String manifestPath) throws Exception {
        JsonObject payload = ModelBundleJson.readObjectFromPath(manifestPath);
        return new ModelBundleManifest(
                ModelBundleJson.requireInt(payload, "bundle_version"),
                ModelBundleJson.requireString(payload, "project"),
                ModelBundleJson.requireString(payload, "model_family"),
                ModelBundleJson.requireString(payload, "model_name"),
                ModelBundleJson.requireString(payload, "model_variant"),
                ModelBundleJson.requireString(payload, "asset_namespace"),
                ModelBundleJson.requireString(payload, "runtime_kind"),
                ModelBundleJson.readStringMap(payload, "artifacts"),
                ModelBundleJson.readOptionalStringMap(payload, "fixtures"),
                ModelBundleJson.readOptionalObject(payload, "metadata")
        );
    }

    public String findArtifact(String key) {
        return artifacts.get(key);
    }

    public String requireArtifact(String key) {
        String value = findArtifact(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required artifact: " + key);
        }
        return value;
    }

    public String findFixture(String key) {
        return fixtures.get(key);
    }

    public int metadataInt(String key, int defaultValue) {
        JsonElement value = metadata.get(key);
        if (value == null || value.isJsonNull()) {
            return defaultValue;
        }
        try {
            return value.getAsInt();
        } catch (RuntimeException ignored) {
            return defaultValue;
        }
    }

    public String metadataString(String key, String defaultValue) {
        JsonElement value = metadata.get(key);
        if (value == null || value.isJsonNull()) {
            return defaultValue;
        }
        try {
            String raw = value.getAsString();
            return raw == null ? defaultValue : raw;
        } catch (RuntimeException ignored) {
            return defaultValue;
        }
    }

    public boolean metadataBoolean(String key, boolean defaultValue) {
        JsonElement value = metadata.get(key);
        if (value == null || value.isJsonNull()) {
            return defaultValue;
        }
        try {
            return value.getAsBoolean();
        } catch (RuntimeException ignored) {
            return defaultValue;
        }
    }

    public JsonObject metadataObject() {
        return metadata.deepCopy();
    }

    public JsonObject metadataObject(String key) {
        JsonElement value = metadata.get(key);
        if (value == null || !value.isJsonObject()) {
            return null;
        }
        return value.getAsJsonObject().deepCopy();
    }
}
