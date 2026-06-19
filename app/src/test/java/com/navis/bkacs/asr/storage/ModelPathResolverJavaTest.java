package com.navis.bkacs.asr.storage;

import com.google.gson.JsonObject;
import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelbundle.AiHubIoContract;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.modelbundle.ModelBundlePaths;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

public class ModelPathResolverJavaTest {
    @Test
    public void installStampChangesWhenBundleIdentityChanges() {
        AsrConfig.ModelConfig config = new AsrConfig.ModelConfig(
                "zipformer/fp32",
                "models/asr/zipformer/fp32",
                "bundle_manifest.json",
                "models/asr/zipformer/fp32"
        );

        String initial = ModelPathResolver.buildInstallStamp(100L, config);
        String afterBuildUpdate = ModelPathResolver.buildInstallStamp(200L, config);
        String afterModelUpdate = ModelPathResolver.buildInstallStamp(
                100L,
                new AsrConfig.ModelConfig(
                        "zipformer/precompiled_qnn_onnx",
                        "models/asr/zipformer/precompiled_qnn_onnx",
                        "bundle_manifest.json",
                        "models/asr/zipformer/precompiled_qnn_onnx"
                )
        );

        Assert.assertNotEquals(initial, afterBuildUpdate);
        Assert.assertNotEquals(initial, afterModelUpdate);
    }

    @Test
    public void resolveModelPaths_mapsBundleArtifacts() throws Exception {
        AsrConfig.ModelConfig config = new AsrConfig.ModelConfig(
                "zipformer/fp32",
                "models/asr/zipformer/fp32",
                "bundle_manifest.json",
                "models/asr/zipformer/fp32"
        );
        ModelBundlePaths bundlePaths = new ModelBundlePaths(
                new File("runtime/asr/zipformer/fp32"),
                "/tmp/asr/zipformer/bundle_manifest.json",
                buildManifest(),
                buildArtifactPaths()
        );

        ModelPathResolver resolver = new ModelPathResolver(
                null,
                config,
                () -> bundlePaths
        );
        ModelPathResolver.ResolvedModelPaths resolved = resolver.resolveModelPaths();

        Assert.assertSame(bundlePaths.manifest, resolved.bundleManifest);
        Assert.assertEquals("/tmp/asr/zipformer/bundle_manifest.json", resolved.bundleManifestPath);
        Assert.assertEquals("/tmp/asr/zipformer/encoder.onnx", resolved.encoderPath);
        Assert.assertEquals("/tmp/asr/zipformer/decoder.onnx", resolved.decoderPath);
        Assert.assertEquals("/tmp/asr/zipformer/joiner.onnx", resolved.joinerPath);
        Assert.assertEquals("/tmp/asr/zipformer/tokens.txt", resolved.tokensPath);
        Assert.assertNull(resolved.encoderExternalDataPath);
        Assert.assertNull(resolved.ioContractPath);
    }

    @Test
    public void resolveModelPaths_preservesAiHubArtifactsAndIoContract() throws Exception {
        AsrConfig.ModelConfig config = new AsrConfig.ModelConfig(
                "zipformer/precompiled_qnn_onnx",
                "models/asr/zipformer/precompiled_qnn_onnx",
                "bundle_manifest.json",
                "models/asr/zipformer/precompiled_qnn_onnx"
        );
        Map<String, String> artifactPaths = buildArtifactPaths();
        artifactPaths.put("encoder_external_data", "/tmp/asr/zipformer/model.bin");
        artifactPaths.put("io_contract", "/tmp/asr/zipformer/io_contract.json");
        ModelBundlePaths bundlePaths = new ModelBundlePaths(
                new File("runtime/asr/zipformer/precompiled_qnn_onnx"),
                "/tmp/asr/zipformer/precompiled_qnn_onnx/bundle_manifest.json",
                buildManifest(),
                artifactPaths,
                AiHubIoContract.fromJson("{"
                        + "\"target_runtime\":\"precompiled_qnn_onnx\","
                        + "\"inputs\":[{\"name\":\"x_lens\",\"dtype\":\"int32\",\"source_dtype\":\"int64\"}],"
                        + "\"special_handling\":[\"truncate_64bit_io required\"]"
                        + "}")
        );

        ModelPathResolver.ResolvedModelPaths resolved = new ModelPathResolver(
                null,
                config,
                () -> bundlePaths
        ).resolveModelPaths();

        Assert.assertEquals("/tmp/asr/zipformer/model.bin", resolved.encoderExternalDataPath);
        Assert.assertEquals("/tmp/asr/zipformer/io_contract.json", resolved.ioContractPath);
        Assert.assertTrue(resolved.aiHubIoContract.requiresInt32Input("x_lens"));
    }

    private static ModelBundleManifest buildManifest() {
        JsonObject metadata = new JsonObject();
        metadata.addProperty("sample_rate", 16000);
        metadata.addProperty("feature_dim", 80);
        metadata.addProperty("blank_id", 0);
        metadata.addProperty("context_size", 2);

        Map<String, String> artifacts = new LinkedHashMap<>();
        artifacts.put("encoder", "encoder.onnx");
        artifacts.put("decoder", "decoder.onnx");
        artifacts.put("joiner", "joiner.onnx");
        artifacts.put("tokens", "tokens.txt");

        return new ModelBundleManifest(
                1,
                "zipformer",
                "zipformer-rnnt",
                "zipformer/fp32",
                "fp32",
                "models/asr/zipformer/fp32",
                "rnnt_greedy",
                artifacts,
                new LinkedHashMap<>(),
                metadata
        );
    }

    private static Map<String, String> buildArtifactPaths() {
        Map<String, String> artifactPaths = new LinkedHashMap<>();
        artifactPaths.put("encoder", "/tmp/asr/zipformer/encoder.onnx");
        artifactPaths.put("decoder", "/tmp/asr/zipformer/decoder.onnx");
        artifactPaths.put("joiner", "/tmp/asr/zipformer/joiner.onnx");
        artifactPaths.put("tokens", "/tmp/asr/zipformer/tokens.txt");
        return artifactPaths;
    }
}
