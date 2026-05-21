package com.navis.bkacs.runtime;

import com.navis.bkacs.modelbundle.ModelBundleManifest;

import org.junit.Assert;
import org.junit.Test;

public class PunctuationProviderAssignmentTest {
    @Test
    public void autoAssignsFixedShapeVpcdModelToQnnAndKeepsTokenizersOnCpu() {
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                fixedVpcdManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.modelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.tokenizerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    @Test
    public void autoKeepsDynamicVpcdNamespaceOnCpu() {
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                dynamicVpcdManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.CPU, assignment.modelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.tokenizerProvider);
    }

    @Test
    public void strictSetsFixedShapeVpcdModelToQnnHtpWithStrictFallbackDisabled() {
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                fixedVpcdManifest(),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.modelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.tokenizerProvider);
        Assert.assertTrue(assignment.strictQnn);
    }

    @Test
    public void strictProbeKeepsQnnModelProviderAndForcesStrictFallbackDisabled() {
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                fixedVpcdManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        PunctuationProviderAssignment strictProbe = assignment.forStrictProbe();

        Assert.assertNotSame(assignment, strictProbe);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, strictProbe.modelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, strictProbe.tokenizerProvider);
        Assert.assertTrue(strictProbe.strictQnn);
    }

    @Test
    public void autoAssignsPrecompiledVpcdModelToQnnAndKeepsTokenizersOnCpu() {
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                precompiledVpcdManifest(),
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        );

        Assert.assertEquals(RuntimeProvider.QNN_HTP, assignment.modelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, assignment.tokenizerProvider);
        Assert.assertFalse(assignment.strictQnn);
    }

    private static ModelBundleManifest fixedVpcdManifest() {
        return manifest("{"
                + "\"bundle_version\":1,"
                + "\"project\":\"vpcd\","
                + "\"model_family\":\"bartpho-seq2seq\","
                + "\"model_name\":\"tourmii/vietnamese-punc-cap-denorm-v1\","
                + "\"model_variant\":\"vpcd_balanced_fixed_1024x128\","
                + "\"asset_namespace\":\"models/punctuation/vpcd/qnn_fixed_1024x128\","
                + "\"runtime_kind\":\"text_seq2seq\","
                + "\"artifacts\":{\"model\":\"model.mobile.onnx\"},"
                + "\"metadata\":{\"quantization\":{\"format\":\"QDQ\",\"fixed_shapes\":true},"
                + "\"qnn_readiness\":{\"model_session_candidate\":true,\"fixed_shapes_ready\":true}}"
                + "}");
    }

    private static ModelBundleManifest dynamicVpcdManifest() {
        return manifest("{"
                + "\"bundle_version\":1,"
                + "\"project\":\"vpcd\","
                + "\"model_family\":\"bartpho-seq2seq\","
                + "\"model_name\":\"tourmii/vietnamese-punc-cap-denorm-v1\","
                + "\"model_variant\":\"vpcd_balanced\","
                + "\"asset_namespace\":\"models/punctuation/vpcd/vpcd_balanced\","
                + "\"runtime_kind\":\"text_seq2seq\","
                + "\"artifacts\":{\"model\":\"model.mobile.onnx\"},"
                + "\"metadata\":{\"quantization\":{\"format\":\"QDQ\",\"fixed_shapes\":false},"
                + "\"qnn_readiness\":{\"model_session_candidate\":true,\"fixed_shapes_ready\":false}}"
                + "}");
    }

    private static ModelBundleManifest precompiledVpcdManifest() {
        return manifest("{"
                + "\"bundle_version\":1,"
                + "\"project\":\"vpcd\","
                + "\"model_family\":\"bartpho-seq2seq\","
                + "\"model_name\":\"tourmii/vietnamese-punc-cap-denorm-v1\","
                + "\"model_variant\":\"precompiled_qnn_onnx\","
                + "\"asset_namespace\":\"models/punctuation/vpcd/precompiled_qnn_onnx\","
                + "\"runtime_kind\":\"onnx\","
                + "\"artifacts\":{\"model\":\"model.mobile.onnx\",\"model_external_data\":\"model.bin\",\"io_contract\":\"io_contract.json\"},"
                + "\"metadata\":{\"aihub\":{\"target_runtime\":\"precompiled_qnn_onnx\",\"components\":{\"model\":{\"target_runtime\":\"precompiled_qnn_onnx\"},\"tokenizer_encode\":{\"target_runtime\":\"cpu_onnx\"},\"tokenizer_decode\":{\"target_runtime\":\"cpu_onnx\"}}}}"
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
