package com.navis.bkacs.modelbundle;

import com.google.gson.JsonObject;

import org.junit.Assert;
import org.junit.Test;

public class ModelBundleManifestTest {
    @Test
    public void fromJson_parsesArtifactManifestV2AndComponentExecutionTruth() throws Exception {
        String json = "{"
                + "\"schema_version\":2,"
                + "\"artifact_id\":\"vpcd__q-aimet-int8-int16-encoder-matmul__s-src1x384-dec1x64__c-aihub-qnn-htp-model\","
                + "\"artifact\":{\"model\":\"vpcd\"},"
                + "\"components\":["
                + "{\"role\":\"model\",\"file\":\"model.onnx\",\"execution_target\":\"qnn-htp\"},"
                + "{\"role\":\"tokenizer_encode\",\"file\":\"tokenizer.encode.onnx\",\"execution_target\":\"cpu\"}],"
                + "\"runtime_metadata\":{\"pad_token_id\":1,\"max_source_length\":384},"
                + "\"fixtures\":{\"golden_samples\":\"golden_samples.jsonl\"}"
                + "}";

        ModelBundleManifest manifest = ModelBundleManifest.fromJson(json);

        Assert.assertEquals(2, manifest.bundleVersion);
        Assert.assertEquals("vpcd", manifest.project);
        Assert.assertEquals("model.onnx", manifest.requireArtifact("model"));
        Assert.assertEquals(1, manifest.metadataInt("pad_token_id", -1));
        Assert.assertEquals(384, manifest.metadataInt("max_source_length", -1));
        Assert.assertEquals("qnn-htp", manifest.metadataObject("components").getAsJsonObject("model").get("execution_target").getAsString());
    }

    @Test
    public void fromJson_parsesGenericBundleManifest() throws Exception {
        String json = "{"
                + "\"bundle_version\":1,"
                + "\"project\":\"zipformer\","
                + "\"model_family\":\"zipformer-rnnt\","
                + "\"model_name\":\"zipformer/fp32\","
                + "\"model_variant\":\"fp32\","
                + "\"asset_namespace\":\"models/asr/zipformer/fp32\","
                + "\"runtime_kind\":\"rnnt_greedy\","
                + "\"artifacts\":{\"encoder\":\"encoder.onnx\",\"decoder\":\"decoder.onnx\",\"joiner\":\"joiner.onnx\",\"tokens\":\"tokens.txt\"},"
                + "\"fixtures\":{\"sample_manifest\":\"sample_manifest.jsonl\"},"
                + "\"metadata\":{\"sample_rate\":16000,\"context_size\":2}"
                + "}";

        ModelBundleManifest manifest = ModelBundleManifest.fromJson(json);

        Assert.assertEquals(1, manifest.bundleVersion);
        Assert.assertEquals("zipformer", manifest.project);
        Assert.assertEquals("zipformer-rnnt", manifest.modelFamily);
        Assert.assertEquals("zipformer/fp32", manifest.modelName);
        Assert.assertEquals("fp32", manifest.modelVariant);
        Assert.assertEquals("models/asr/zipformer/fp32", manifest.assetNamespace);
        Assert.assertEquals("rnnt_greedy", manifest.runtimeKind);
        Assert.assertEquals("encoder.onnx", manifest.requireArtifact("encoder"));
        Assert.assertEquals("sample_manifest.jsonl", manifest.findFixture("sample_manifest"));
        Assert.assertEquals(16000, manifest.metadataInt("sample_rate", -1));
        Assert.assertEquals(2, manifest.metadataInt("context_size", -1));
        Assert.assertEquals(-1, manifest.metadataInt("missing_key", -1));
    }

    @Test
    public void fromJson_exposesNestedMetadataForQuantizedBundles() throws Exception {
        String json = "{"
                + "\"bundle_version\":1,"
                + "\"project\":\"vpcd\","
                + "\"model_family\":\"bartpho-seq2seq\","
                + "\"model_name\":\"tourmii/vietnamese-punc-cap-denorm-v1\","
                + "\"model_variant\":\"vpcd_balanced\","
                + "\"asset_namespace\":\"models/punctuation/vpcd\","
                + "\"runtime_kind\":\"text_seq2seq\","
                + "\"artifacts\":{\"model\":\"model.mobile.onnx\"},"
                + "\"fixtures\":{},"
                + "\"metadata\":{"
                + "\"qnn_candidate\":true,"
                + "\"quantization\":{\"format\":\"QDQ\",\"activation_type\":\"quint16\",\"weight_type\":\"quint8\",\"fixed_shapes\":false},"
                + "\"qnn_readiness\":{\"target_backend\":\"qnn_htp\",\"fixed_shapes_ready\":false}"
                + "}"
                + "}";

        ModelBundleManifest manifest = ModelBundleManifest.fromJson(json);

        Assert.assertTrue(manifest.metadataBoolean("qnn_candidate", false));

        JsonObject quantization = manifest.metadataObject("quantization");
        Assert.assertNotNull(quantization);
        Assert.assertEquals("QDQ", quantization.get("format").getAsString());
        Assert.assertEquals("quint16", quantization.get("activation_type").getAsString());
        Assert.assertEquals("quint8", quantization.get("weight_type").getAsString());
        Assert.assertFalse(quantization.get("fixed_shapes").getAsBoolean());

        JsonObject qnnReadiness = manifest.metadataObject("qnn_readiness");
        Assert.assertNotNull(qnnReadiness);
        Assert.assertEquals("qnn_htp", qnnReadiness.get("target_backend").getAsString());
        Assert.assertFalse(qnnReadiness.get("fixed_shapes_ready").getAsBoolean());
        Assert.assertNull(manifest.metadataObject("missing_object"));
    }

    @Test
    public void fromJson_preservesAiHubMetadataAndExtraArtifacts() throws Exception {
        String json = "{"
                + "\"bundle_version\":1,"
                + "\"project\":\"zipformer\","
                + "\"model_family\":\"zipformer-rnnt\","
                + "\"model_name\":\"zipformer/precompiled_qnn_onnx\","
                + "\"model_variant\":\"precompiled_qnn_onnx\","
                + "\"asset_namespace\":\"models/asr/zipformer/precompiled_qnn_onnx\","
                + "\"runtime_kind\":\"onnx\","
                + "\"artifacts\":{\"encoder\":\"encoder.onnx\",\"encoder_external_data\":\"model.bin\",\"io_contract\":\"io_contract.json\"},"
                + "\"fixtures\":{},"
                + "\"metadata\":{\"aihub\":{\"target_runtime\":\"precompiled_qnn_onnx\",\"compiled_artifact_key\":\"encoder\"}}"
                + "}";

        ModelBundleManifest manifest = ModelBundleManifest.fromJson(json);

        Assert.assertEquals("model.bin", manifest.requireArtifact("encoder_external_data"));
        Assert.assertEquals("io_contract.json", manifest.requireArtifact("io_contract"));

        JsonObject aiHub = manifest.metadataObject("aihub");
        Assert.assertNotNull(aiHub);
        Assert.assertEquals("precompiled_qnn_onnx", aiHub.get("target_runtime").getAsString());
        Assert.assertEquals("encoder", aiHub.get("compiled_artifact_key").getAsString());
    }

    @Test
    public void fromJson_missingRequiredField_throws() {
        String json = "{"
                + "\"bundle_version\":1,"
                + "\"model_family\":\"zipformer-rnnt\","
                + "\"model_name\":\"zipformer/fp32\","
                + "\"model_variant\":\"fp32\","
                + "\"asset_namespace\":\"models/asr/zipformer/fp32\","
                + "\"runtime_kind\":\"rnnt_greedy\","
                + "\"artifacts\":{\"encoder\":\"encoder.onnx\"},"
                + "\"fixtures\":{},"
                + "\"metadata\":{}"
                + "}";

        try {
            ModelBundleManifest.fromJson(json);
            Assert.fail("Expected missing project field to throw");
        } catch (Exception expected) {
            Assert.assertTrue(expected.getMessage().contains("project"));
        }
    }
}
