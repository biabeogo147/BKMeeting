package com.navis.bkacs.modelartifact;

import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.junit.Assert;
import org.junit.Test;

public class ModelArtifactIndexTest {
    private static final String ZIPFORMER_FP32_ID =
            "zipformer__q-none-fp32-fp32-none__s-enc1x2009x80-dec1x2-join1x512__c-none-cpu-none";
    private static final String ZIPFORMER_NPU_ID =
            "zipformer__q-aimet-int8-int16-encoder-matmul__s-enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder";

    @Test
    public void parsesCanonicalIndexAndSelectsByRuntimeSurface() {
        String json = "{"
                + "\"schema_version\":1,"
                + "\"artifacts\":["
                + artifactJson("fp32-fixed-shape", ZIPFORMER_FP32_ID, "cpu", "cpuCompat")
                + ","
                + artifactJson(
                        "aimet-int8-int16-encoder-matmul",
                        ZIPFORMER_NPU_ID,
                        "qnn-htp",
                        "qnnOfficialArm64"
                )
                + "]}";

        ModelArtifactIndex index = ModelArtifactIndex.fromJson(json);
        RuntimeSurfaceModelPolicy policy = new RuntimeSurfaceModelPolicy(index);

        Assert.assertEquals(
                ZIPFORMER_FP32_ID,
                policy.require("zipformer", RuntimeTargetProfile.ARM64_CPU_COMPAT).artifactId
        );
        Assert.assertEquals(
                ZIPFORMER_NPU_ID,
                policy.require("zipformer", RuntimeTargetProfile.ARM64_QNN_PACKAGED).artifactId
        );
    }

    @Test
    public void rejectsDuplicateArtifactIdentity() {
        String row = artifactJson("fp32-fixed-shape", ZIPFORMER_FP32_ID, "cpu", "cpuCompat");
        String json = "{\"schema_version\":1,\"artifacts\":[" + row + "," + row + "]}";

        IllegalArgumentException error = Assert.assertThrows(
                IllegalArgumentException.class,
                () -> ModelArtifactIndex.fromJson(json)
        );

        Assert.assertTrue(error.getMessage().contains("duplicate"));
    }

    @Test
    public void rejectsUnsafeManifestPath() {
        String json = "{\"schema_version\":1,\"artifacts\":[{"
                + "\"model\":\"zipformer\","
                + "\"configuration\":\"fp32-fixed-shape\","
                + "\"artifact_id\":\"" + ZIPFORMER_FP32_ID + "\","
                + "\"manifest\":\"../manifest.json\","
                + "\"representation\":\"onnx-fp32-fixed-shape\","
                + "\"execution_target\":\"cpu\","
                + "\"build_surfaces\":[\"cpuCompat\"]"
                + "}]}";

        IllegalArgumentException error = Assert.assertThrows(
                IllegalArgumentException.class,
                () -> ModelArtifactIndex.fromJson(json)
        );

        Assert.assertTrue(error.getMessage().contains("relative"));
    }

    private static String artifactJson(
            String configuration,
            String artifactId,
            String target,
            String surface
    ) {
        return "{"
                + "\"model\":\"zipformer\","
                + "\"configuration\":\"" + configuration + "\","
                + "\"artifact_id\":\"" + artifactId + "\","
                + "\"manifest\":\"manifests/zipformer/" + configuration + "/" + target + ".json\","
                + "\"representation\":\""
                + ("cpu".equals(target) ? "onnx-fp32-fixed-shape" : "onnx-epcontext-external-binary")
                + "\","
                + "\"execution_target\":\"" + target + "\","
                + "\"build_surfaces\":[\"" + surface + "\",\"benchmark\"]"
                + "}";
    }
}
