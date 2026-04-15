package com.navis.bkacs.modelbundle;

import org.junit.Assert;
import org.junit.Test;

public class ModelBundleManifestTest {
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
