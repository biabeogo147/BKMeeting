package com.navis.bkacs.modelartifact;

import org.junit.Assert;
import org.junit.Test;

public class ModelArtifactManifestTest {
    private static final String ARTIFACT_ID =
            "zipformer__q-aimet-int8-int16-encoder-matmul__s-enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder";

    @Test
    public void parsesUniqueComponentsAndProviderTruth() {
        String json = "{\"schema_version\":2,"
                + "\"artifact_id\":\"" + ARTIFACT_ID + "\","
                + "\"components\":["
                + component("encoder", "artifacts/zipformer/npu/encoder.onnx", "qnn-htp")
                + ","
                + component("decoder", "artifacts/zipformer/shared/decoder.onnx", "cpu")
                + "]}";

        ModelArtifactManifest manifest = ModelArtifactManifest.fromJson(json);

        Assert.assertEquals(ARTIFACT_ID, manifest.artifactId);
        Assert.assertEquals("qnn-htp", manifest.requireComponent("encoder").executionTarget);
        Assert.assertEquals("cpu", manifest.requireComponent("decoder").executionTarget);
    }

    @Test
    public void rejectsDuplicateRoles() {
        String row = component("encoder", "artifacts/zipformer/npu/encoder.onnx", "qnn-htp");
        String json = "{\"schema_version\":2,"
                + "\"artifact_id\":\"" + ARTIFACT_ID + "\","
                + "\"components\":[" + row + "," + row + "]}";

        IllegalArgumentException error = Assert.assertThrows(
                IllegalArgumentException.class,
                () -> ModelArtifactManifest.fromJson(json)
        );

        Assert.assertTrue(error.getMessage().contains("duplicate"));
    }

    @Test
    public void rejectsUnsafeComponentPathOrInvalidChecksum() {
        String json = "{\"schema_version\":2,"
                + "\"artifact_id\":\"" + ARTIFACT_ID + "\","
                + "\"components\":["
                + component("encoder", "../encoder.onnx", "qnn-htp")
                + "]}";

        IllegalArgumentException error = Assert.assertThrows(
                IllegalArgumentException.class,
                () -> ModelArtifactManifest.fromJson(json)
        );

        Assert.assertTrue(error.getMessage().contains("relative"));
    }

    @Test
    public void parsesFixedShapeAndTokenizerRuntimeMetadata() {
        String json = "{\"schema_version\":2,"
                + "\"artifact_id\":\"" + ARTIFACT_ID + "\","
                + "\"components\":["
                + component("model", "artifacts/vpcd/model.onnx", "cpu")
                + "],"
                + "\"runtime_metadata\":{"
                + "\"fixed_encoder_frames\":2009,"
                + "\"pad_token_id\":1,"
                + "\"eos_token_id\":2,"
                + "\"decoder_start_token_id\":2,"
                + "\"max_source_length\":384,"
                + "\"input_text_case\":\"lower\""
                + "}}";

        ModelArtifactManifest manifest = ModelArtifactManifest.fromJson(json);

        Assert.assertEquals(2009, manifest.fixedEncoderFrames);
        Assert.assertEquals(1, manifest.padTokenId);
        Assert.assertEquals(2, manifest.eosTokenId);
        Assert.assertEquals(2, manifest.decoderStartTokenId);
        Assert.assertEquals(384, manifest.maxSourceLength);
        Assert.assertEquals("lower", manifest.inputTextCase);
    }

    private static String component(String role, String file, String target) {
        return "{"
                + "\"role\":\"" + role + "\","
                + "\"file\":\"" + file + "\","
                + "\"format\":\"onnx\","
                + "\"precision\":\"fp32\","
                + "\"quantization_engine\":\"none\","
                + "\"quantization_scope\":\"none\","
                + "\"execution_target\":\"" + target + "\","
                + "\"checksum\":\"" + "a".repeat(64) + "\""
                + "}";
    }
}
