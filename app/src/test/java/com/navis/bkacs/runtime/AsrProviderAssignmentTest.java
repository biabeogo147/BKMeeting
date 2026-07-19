package com.navis.bkacs.runtime;

import com.navis.bkacs.modelartifact.ModelArtifactManifest;

import org.junit.Assert;
import org.junit.Test;

public class AsrProviderAssignmentTest {
    @Test
    public void strictManifestAssignsOnlyEncoderToQnnHtp() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                manifest("qnn-htp", "cpu", "cpu"),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
        Assert.assertTrue(assignment.strictQnn);
    }

    @Test
    public void cpuManifestAssignsEveryComponentToCpu() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                manifest("cpu", "cpu", "cpu"),
                new RuntimeConfig()
        );

        Assert.assertEquals(RuntimeProvider.CPU, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    @Test(expected = IllegalStateException.class)
    public void strictRuntimeRejectsManifestWithoutQnnComponent() {
        AsrProviderAssignment.resolve(
                manifest("cpu", "cpu", "cpu"),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false)
        );
    }

    private static ModelArtifactManifest manifest(
            String encoderTarget,
            String decoderTarget,
            String joinerTarget
    ) {
        return ModelArtifactManifest.fromJson("{"
                + "\"schema_version\":2,"
                + "\"artifact_id\":\"zipformer__canonical\","
                + "\"components\":["
                + component("encoder", encoderTarget) + ","
                + component("decoder", decoderTarget) + ","
                + component("joiner", joinerTarget) + "]"
                + "}");
    }

    private static String component(String role, String target) {
        return "{"
                + "\"role\":\"" + role + "\","
                + "\"file\":\"artifacts/zipformer/" + role + ".onnx\","
                + "\"format\":\"onnx\","
                + "\"precision\":\"fp32\","
                + "\"quantization_engine\":\"none\","
                + "\"quantization_scope\":\"none\","
                + "\"execution_target\":\"" + target + "\","
                + "\"checksum\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\""
                + "}";
    }
}
