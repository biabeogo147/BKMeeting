package com.navis.bkacs.asr.storage;

import com.google.gson.JsonObject;
import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.modelbundle.ModelBundlePaths;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

public class ModelPathResolverJavaTest {
    @Test
    public void buildAssetPathFollowsConfig() {
        AsrConfig.ModelConfig config = new AsrConfig.ModelConfig(
                "vietasr-finetune/fp32",
                "models/asr/vietasr-finetune/fp32",
                "encoder.onnx",
                "decoder.onnx",
                "joiner.onnx",
                "tokens.txt",
                "models/asr/vietasr-finetune/fp32"
        );

        String path = ModelPathResolver.buildAssetPath(config.assetsModelDir, config.encoderFileName);

        Assert.assertEquals("models/asr/vietasr-finetune/fp32/encoder.onnx", path);
    }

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
                        "zipformer/qnn_u16u8",
                        "models/asr/zipformer/qnn_u16u8",
                        "bundle_manifest.json",
                        "models/asr/zipformer/qnn_u16u8"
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
