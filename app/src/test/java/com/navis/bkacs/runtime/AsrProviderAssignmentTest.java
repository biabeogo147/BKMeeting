package com.navis.bkacs.runtime;

import com.navis.bkacs.modelbundle.ModelBundleManifest;

import org.junit.Assert;
import org.junit.Test;

public class AsrProviderAssignmentTest {
    @Test
    public void artifactManifestV2AssignsOnlyEncoderToQnn() {
        ModelBundleManifest manifest = manifest("{"
                + "\"schema_version\":2,"
                + "\"artifact_id\":\"zipformer__q-none-fp32-fp32-none__s-enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder\","
                + "\"artifact\":{\"model\":\"zipformer\"},"
                + "\"components\":["
                + "{\"role\":\"encoder\",\"file\":\"encoder.onnx\",\"execution_target\":\"qnn-htp\"},"
                + "{\"role\":\"decoder\",\"file\":\"decoder.onnx\",\"execution_target\":\"cpu\"},"
                + "{\"role\":\"joiner\",\"file\":\"joiner.onnx\",\"execution_target\":\"cpu\"}]"
                + "}");
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                manifest.modelName,
                manifest,
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
    }

    @Test
    public void cpuOnlyAssignsAllAsrComponentsToCpu() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/precompiled_qnn_onnx",
                precompiledZipformerManifest(),
                new RuntimeConfig()
        );

        Assert.assertEquals(RuntimeProvider.CPU, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    @Test
    public void autoAssignsPrecompiledZipformerEncoderToQnnHtp() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/precompiled_qnn_onnx",
                precompiledZipformerManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    @Test
    public void autoKeepsFp32ZipformerOnCpu() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/fp32",
                fp32ZipformerManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.CPU, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
    }

    @Test
    public void autoDoesNotTreatRetiredQuantizedZipformerVariantAsQnnCapable() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/qnn_u16u8",
                retiredQuantizedZipformerManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.CPU, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    @Test
    public void strictDisablesCpuFallbackForPrecompiledQnnComponents() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/precompiled_qnn_onnx",
                precompiledZipformerManifest(),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
        Assert.assertTrue(assignment.strictQnn);
    }

    @Test
    public void qnnCpuTestUsesQnnCpuForPrecompiledEncoderOnly() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/precompiled_qnn_onnx",
                precompiledZipformerManifest(),
                new RuntimeConfig(ExecutionMode.QNN_CPU_TEST, "cpu", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_CPU, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.joinerProvider);
    }

    @Test
    public void autoAssignsPrecompiledZipformerDecoderAndJoinerToQnnWhenManifestMarksThemAsPrecompiled() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/precompiled_qnn_onnx",
                precompiledZipformerAllThreeQnnManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.encoderProvider);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.decoderProvider);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.joinerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    @Test
    public void strictProbeKeepsQnnProvidersAndForcesStrictFallbackDisabled() {
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                "zipformer/precompiled_qnn_onnx",
                precompiledZipformerManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        AsrProviderAssignment strictProbe = assignment.forStrictProbe();

        Assert.assertNotSame(assignment, strictProbe);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, strictProbe.encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, strictProbe.decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, strictProbe.joinerProvider);
        Assert.assertTrue(strictProbe.strictQnn);
    }

    private static ModelBundleManifest fp32ZipformerManifest() {
        return manifest("{"
                + "\"bundle_version\":1,"
                + "\"project\":\"zipformer\","
                + "\"model_family\":\"zipformer-rnnt\","
                + "\"model_name\":\"zipformer/fp32\","
                + "\"model_variant\":\"fp32\","
                + "\"asset_namespace\":\"models/asr/zipformer/fp32\","
                + "\"runtime_kind\":\"rnnt_greedy\","
                + "\"artifacts\":{\"encoder\":\"encoder.onnx\",\"decoder\":\"decoder.onnx\",\"joiner\":\"joiner.onnx\",\"tokens\":\"tokens.txt\"},"
                + "\"metadata\":{}"
                + "}");
    }

    private static ModelBundleManifest precompiledZipformerManifest() {
        return manifest("{"
                + "\"bundle_version\":1,"
                + "\"project\":\"zipformer\","
                + "\"model_family\":\"zipformer-rnnt\","
                + "\"model_name\":\"zipformer/precompiled_qnn_onnx\","
                + "\"model_variant\":\"precompiled_qnn_onnx\","
                + "\"asset_namespace\":\"models/asr/zipformer/precompiled_qnn_onnx\","
                + "\"runtime_kind\":\"onnx\","
                + "\"artifacts\":{\"encoder\":\"encoder.onnx\",\"decoder\":\"decoder.onnx\",\"joiner\":\"joiner.onnx\",\"tokens\":\"tokens.txt\",\"encoder_external_data\":\"model.bin\",\"io_contract\":\"io_contract.json\"},"
                + "\"metadata\":{\"aihub\":{\"target_runtime\":\"precompiled_qnn_onnx\",\"components\":{\"encoder\":{\"target_runtime\":\"precompiled_qnn_onnx\"},\"decoder\":{\"target_runtime\":\"cpu_onnx\"},\"joiner\":{\"target_runtime\":\"cpu_onnx\"}}}}"
                + "}");
    }

    private static ModelBundleManifest retiredQuantizedZipformerManifest() {
        return manifest("{"
                + "\"bundle_version\":1,"
                + "\"project\":\"zipformer\","
                + "\"model_family\":\"zipformer-rnnt\","
                + "\"model_name\":\"zipformer/qnn_u16u8\","
                + "\"model_variant\":\"qnn_u16u8\","
                + "\"asset_namespace\":\"models/asr/zipformer/qnn_u16u8\","
                + "\"runtime_kind\":\"onnx\","
                + "\"artifacts\":{\"encoder\":\"encoder.onnx\",\"decoder\":\"decoder.onnx\",\"joiner\":\"joiner.onnx\",\"tokens\":\"tokens.txt\"},"
                + "\"metadata\":{\"quantization\":{\"format\":\"QDQ\",\"fixed_shapes\":true},\"qnn_readiness\":{\"target_backend\":\"qnn_htp\",\"fixed_shapes_ready\":true}}"
                + "}");
    }

    private static ModelBundleManifest precompiledZipformerAllThreeQnnManifest() {
        return manifest("{"
                + "\"bundle_version\":1,"
                + "\"project\":\"zipformer\","
                + "\"model_family\":\"zipformer-rnnt\","
                + "\"model_name\":\"zipformer/precompiled_qnn_onnx\","
                + "\"model_variant\":\"precompiled_qnn_onnx\","
                + "\"asset_namespace\":\"models/asr/zipformer/precompiled_qnn_onnx\","
                + "\"runtime_kind\":\"onnx\","
                + "\"artifacts\":{\"encoder\":\"encoder.onnx\",\"decoder\":\"decoder.onnx\",\"joiner\":\"joiner.onnx\",\"tokens\":\"tokens.txt\",\"encoder_external_data\":\"model.bin\",\"io_contract\":\"io_contract.json\"},"
                + "\"metadata\":{\"aihub\":{\"target_runtime\":\"precompiled_qnn_onnx\",\"components\":{\"encoder\":{\"target_runtime\":\"precompiled_qnn_onnx\"},\"decoder\":{\"target_runtime\":\"precompiled_qnn_onnx\"},\"joiner\":{\"target_runtime\":\"precompiled_qnn_onnx\"}}}}"
                + "}");
    }

    private static ModelBundleManifest manifest(String json) {
        try {
            return ModelBundleManifest.fromJson(json);
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }
}
