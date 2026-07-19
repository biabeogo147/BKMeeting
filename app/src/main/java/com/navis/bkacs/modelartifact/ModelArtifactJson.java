package com.navis.bkacs.modelartifact;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

final class ModelArtifactJson {
    private ModelArtifactJson() {
    }

    static JsonObject readObject(String json) {
        JsonElement element = JsonParser.parseString(json);
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("Bundle manifest root must be a JSON object");
        }
        return element.getAsJsonObject();
    }

    static JsonObject readObjectFromPath(String path) throws Exception {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return readObject(builder.toString());
    }

    static int requireInt(JsonObject payload, String key) {
        JsonElement value = payload == null ? null : payload.get(key);
        if (value == null || value.isJsonNull()) {
            throw new IllegalArgumentException("Missing required int field: " + key);
        }
        try {
            return value.getAsInt();
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Invalid int field: " + key, error);
        }
    }

    static String requireString(JsonObject payload, String key) {
        JsonElement rawValue = payload == null ? null : payload.get(key);
        String value = rawValue == null || rawValue.isJsonNull()
                ? ""
                : rawValue.getAsString().trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Missing required string field: " + key);
        }
        return value;
    }

    static Map<String, String> readStringMap(JsonObject payload, String key) {
        JsonObject mapObject = readRequiredObject(payload, key);
        return toStringMap(mapObject);
    }

    static Map<String, String> readOptionalStringMap(JsonObject payload, String key) {
        JsonObject mapObject = readOptionalObject(payload, key);
        return mapObject == null ? Collections.emptyMap() : toStringMap(mapObject);
    }

    static JsonObject readOptionalObject(JsonObject payload, String key) {
        JsonElement element = payload == null ? null : payload.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("Field must be a JSON object: " + key);
        }
        return element.getAsJsonObject();
    }

    private static JsonObject readRequiredObject(JsonObject payload, String key) {
        JsonObject mapObject = readOptionalObject(payload, key);
        if (mapObject == null) {
            throw new IllegalArgumentException("Missing required object field: " + key);
        }
        return mapObject;
    }

    private static Map<String, String> toStringMap(JsonObject payload) {
        Map<String, String> map = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : payload.entrySet()) {
            String childKey = entry.getKey();
            JsonElement childValue = entry.getValue();
            map.put(childKey, childValue == null || childValue.isJsonNull() ? "" : childValue.getAsString());
        }
        return Collections.unmodifiableMap(map);
    }
}
