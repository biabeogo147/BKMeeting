package com.navis.bkacs.runtime;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.navis.bkacs.modelbundle.ModelBundleManifest;

final class ModelBundleQnnCapability {
    private static final String PRECOMPILED_QNN_ONNX = "precompiled_qnn_onnx";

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

    static boolean isZipformerEncoderQnnCandidate(ModelBundleManifest manifest) {
        if (manifest == null) {
            return false;
        }
        return isZipformerComponentQnnCandidate(manifest, "encoder");
    }

    static boolean isZipformerDecoderQnnCandidate(ModelBundleManifest manifest) {
        return isZipformerComponentQnnCandidate(manifest, "decoder");
    }

    static boolean isZipformerJoinerQnnCandidate(ModelBundleManifest manifest) {
        return isZipformerComponentQnnCandidate(manifest, "joiner");
    }

    static boolean isVpcdModelQnnCandidate(ModelBundleManifest manifest) {
        return isFixedShapeVpcdQnnCandidate(manifest) || isAiHubComponentTargetRuntime(manifest, "model");
    }

    private static boolean isZipformerComponentQnnCandidate(ModelBundleManifest manifest, String componentKey) {
        return isAiHubComponentTargetRuntime(manifest, componentKey);
    }

    private static boolean isAiHubComponentTargetRuntime(ModelBundleManifest manifest, String componentKey) {
        JsonObject componentTruth = manifest == null ? null : manifest.metadataObject("components");
        JsonObject directComponent = objectValue(componentTruth, componentKey);
        if (directComponent != null) {
            return "qnn-htp".equalsIgnoreCase(stringValue(directComponent, "execution_target", ""));
        }
        JsonObject aiHub = manifest == null ? null : manifest.metadataObject("aihub");
        if (aiHub == null) {
            return false;
        }
        if (!PRECOMPILED_QNN_ONNX.equalsIgnoreCase(stringValue(aiHub, "target_runtime", ""))) {
            return false;
        }
        JsonObject components = objectValue(aiHub, "components");
        JsonObject component = objectValue(components, componentKey);
        return component != null
                && PRECOMPILED_QNN_ONNX.equalsIgnoreCase(stringValue(component, "target_runtime", ""));
    }

    private static String stringValue(JsonObject object, String key, String defaultValue) {
        JsonElement value = object.get(key);
        return value == null || !value.isJsonPrimitive() ? defaultValue : value.getAsString();
    }

    private static boolean booleanValue(JsonObject object, String key, boolean defaultValue) {
        JsonElement value = object.get(key);
        return value == null || !value.isJsonPrimitive() ? defaultValue : value.getAsBoolean();
    }

    private static JsonObject objectValue(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || !value.isJsonObject() ? null : value.getAsJsonObject();
    }
}
