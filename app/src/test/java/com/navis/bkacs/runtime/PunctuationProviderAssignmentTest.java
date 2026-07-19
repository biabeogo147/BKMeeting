package com.navis.bkacs.runtime;

import com.navis.bkacs.modelartifact.ModelArtifactManifest;

import org.junit.Assert;
import org.junit.Test;

public class PunctuationProviderAssignmentTest {
    @Test
    public void strictManifestAssignsModelToQnnAndTokenizerToCpu() {
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                manifest("qnn-htp"),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.modelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.tokenizerProvider);
        Assert.assertTrue(assignment.strictQnn);
    }

    @Test
    public void cpuManifestKeepsVpcdOnCpu() {
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                manifest("cpu"),
                new RuntimeConfig()
        );

        Assert.assertEquals(RuntimeProvider.CPU, assignment.modelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.tokenizerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    @Test(expected = IllegalStateException.class)
    public void strictRuntimeRejectsCpuVpcdArtifact() {
        PunctuationProviderAssignment.resolve(
                manifest("cpu"),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false)
        );
    }

    private static ModelArtifactManifest manifest(String target) {
        return ModelArtifactManifest.fromJson("{"
                + "\"schema_version\":2,"
                + "\"artifact_id\":\"vpcd__canonical\","
                + "\"components\":["
                + component("model", target) + ","
                + component("tokenizer_encode", "cpu") + "]"
                + "}");
    }

    private static String component(String role, String target) {
        return "{"
                + "\"role\":\"" + role + "\","
                + "\"file\":\"artifacts/vpcd/" + role + ".onnx\","
                + "\"format\":\"onnx\","
                + "\"precision\":\"fp32\","
                + "\"quantization_engine\":\"none\","
                + "\"quantization_scope\":\"none\","
                + "\"execution_target\":\"" + target + "\","
                + "\"checksum\":\"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb\""
                + "}";
    }
}
