package com.navis.bkacs.modelartifact;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class AiHubIoContract {
    private static final AiHubIoContract NONE = new AiHubIoContract(
            "",
            Collections.emptyList(),
            Collections.emptyList(),
            Collections.emptyList()
    );

    public final String targetRuntime;
    public final List<TensorSpec> inputs;
    public final List<TensorSpec> outputs;
    public final List<String> specialHandling;

    private AiHubIoContract(
            String targetRuntime,
            List<TensorSpec> inputs,
            List<TensorSpec> outputs,
            List<String> specialHandling
    ) {
        this.targetRuntime = targetRuntime == null ? "" : targetRuntime;
        this.inputs = Collections.unmodifiableList(new ArrayList<>(inputs));
        this.outputs = Collections.unmodifiableList(new ArrayList<>(outputs));
        this.specialHandling = Collections.unmodifiableList(new ArrayList<>(specialHandling));
    }

    public static AiHubIoContract none() {
        return NONE;
    }

    public static AiHubIoContract fromJson(String json) {
        JsonObject payload = ModelArtifactJson.readObject(json);
        return fromObject(payload);
    }

    public static AiHubIoContract fromPath(String path) throws Exception {
        JsonObject payload = ModelArtifactJson.readObjectFromPath(path);
        return fromObject(payload);
    }

    public static AiHubIoContract fromOptionalPath(String path) throws Exception {
        if (path == null || path.trim().isEmpty()) {
            return none();
        }
        return fromPath(path);
    }

    public boolean isPresent() {
        return !targetRuntime.isEmpty()
                || !inputs.isEmpty()
                || !outputs.isEmpty()
                || !specialHandling.isEmpty();
    }

    public boolean requiresTruncate64BitIo() {
        for (String entry : specialHandling) {
            if (normalize(entry).contains("truncate_64bit_io")) {
                return true;
            }
        }
        return false;
    }

    public boolean requiresInt32Input(String inputName) {
        TensorSpec input = findInput(inputName);
        if (input == null) {
            return false;
        }
        return "int32".equals(normalize(input.dtype))
                && "int64".equals(normalize(input.sourceDtype));
    }

    public TensorSpec findInput(String inputName) {
        return findByName(inputs, inputName);
    }

    public TensorSpec findOutput(String outputName) {
        return findByName(outputs, outputName);
    }

    private static TensorSpec findByName(List<TensorSpec> specs, String name) {
        String normalized = normalize(name);
        for (TensorSpec spec : specs) {
            if (normalize(spec.name).equals(normalized)) {
                return spec;
            }
        }
        return null;
    }

    private static AiHubIoContract fromObject(JsonObject payload) {
        if (payload == null) {
            return none();
        }
        return new AiHubIoContract(
                readOptionalString(payload, "target_runtime"),
                readTensorSpecs(payload, "inputs"),
                readTensorSpecs(payload, "outputs"),
                readStringList(payload, "special_handling")
        );
    }

    private static List<TensorSpec> readTensorSpecs(JsonObject payload, String key) {
        JsonElement element = payload.get(key);
        if (element == null || !element.isJsonArray()) {
            return Collections.emptyList();
        }
        List<TensorSpec> specs = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item == null || !item.isJsonObject()) {
                continue;
            }
            JsonObject object = item.getAsJsonObject();
            specs.add(new TensorSpec(
                    readOptionalString(object, "name"),
                    readShape(object.getAsJsonArray("shape")),
                    readOptionalString(object, "dtype"),
                    readOptionalString(object, "source_dtype")
            ));
        }
        return specs;
    }

    private static long[] readShape(JsonArray shapeArray) {
        if (shapeArray == null || shapeArray.size() == 0) {
            return new long[0];
        }
        long[] shape = new long[shapeArray.size()];
        for (int index = 0; index < shapeArray.size(); index++) {
            JsonElement element = shapeArray.get(index);
            try {
                shape[index] = element == null || element.isJsonNull() ? -1L : element.getAsLong();
            } catch (RuntimeException ignored) {
                shape[index] = -1L;
            }
        }
        return shape;
    }

    private static List<String> readStringList(JsonObject payload, String key) {
        JsonElement element = payload.get(key);
        if (element == null || !element.isJsonArray()) {
            return Collections.emptyList();
        }
        List<String> values = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            values.add(item == null || item.isJsonNull() ? "" : item.getAsString());
        }
        return values;
    }

    private static String readOptionalString(JsonObject payload, String key) {
        JsonElement element = payload == null ? null : payload.get(key);
        if (element == null || element.isJsonNull()) {
            return "";
        }
        try {
            return element.getAsString();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.US);
    }

    public static final class TensorSpec {
        public final String name;
        public final long[] shape;
        public final String dtype;
        public final String sourceDtype;

        private TensorSpec(String name, long[] shape, String dtype, String sourceDtype) {
            this.name = name == null ? "" : name;
            this.shape = shape == null ? new long[0] : shape.clone();
            this.dtype = dtype == null ? "" : dtype;
            this.sourceDtype = sourceDtype == null ? "" : sourceDtype;
        }
    }
}
