package com.navis.bkacs.runtime;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.navis.bkacs.modelbundle.ModelBundleManifest;

final class ModelBundleQnnCapability {
    private ModelBundleQnnCapability() {
    }

    static boolean isQuantizedFixedShape(ModelBundleManifest manifest) {
        if (manifest == null) {
            return false;
        }
        JsonObject quantization = manifest.metadataObject("quantization");
        if (quantization == null) {
            return false;
        }
        String format = stringValue(quantization, "format", "");
        return "QDQ".equalsIgnoreCase(format) && booleanValue(quantization, "fixed_shapes", false);
    }

    static boolean isFixedShapeVpcdQnnCandidate(ModelBundleManifest manifest) {
        if (!isQuantizedFixedShape(manifest)) {
            return false;
        }
        JsonObject qnnReadiness = manifest.metadataObject("qnn_readiness");
        return qnnReadiness != null
                && booleanValue(qnnReadiness, "model_session_candidate", false)
                && booleanValue(qnnReadiness, "fixed_shapes_ready", false);
    }

    private static String stringValue(JsonObject object, String key, String defaultValue) {
        JsonElement value = object.get(key);
        return value == null || !value.isJsonPrimitive() ? defaultValue : value.getAsString();
    }

    private static boolean booleanValue(JsonObject object, String key, boolean defaultValue) {
        JsonElement value = object.get(key);
        return value == null || !value.isJsonPrimitive() ? defaultValue : value.getAsBoolean();
    }
}
