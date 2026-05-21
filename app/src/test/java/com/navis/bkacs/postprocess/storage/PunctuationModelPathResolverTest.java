package com.navis.bkacs.postprocess.storage;

import com.google.gson.JsonObject;
import com.navis.bkacs.modelbundle.AiHubIoContract;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.modelbundle.ModelBundlePaths;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

public class PunctuationModelPathResolverTest {
    @Test
    public void resolveModelPaths_mapsSharedBundleArtifacts() throws Exception {
        PostProcessConfig.ModelConfig modelConfig = new PostProcessConfig.ModelConfig(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "models/punctuation/vpcd/vpcd_balanced",
                "bundle_manifest.json",
                "models/punctuation/vpcd/vpcd_balanced"
        );
        ModelBundlePaths bundlePaths = new ModelBundlePaths(
                new File("runtime/punctuation/vpcd"),
                "/tmp/punctuation/bundle_manifest.json",
                buildManifest(),
                buildArtifactPaths()
        );

        PunctuationModelPathResolver resolver = new PunctuationModelPathResolver(
                modelConfig,
                () -> bundlePaths
        );
        PunctuationModelPathResolver.ResolvedModelPaths resolved = resolver.resolveModelPaths();

        Assert.assertSame(bundlePaths.manifest, resolved.bundleManifest);
        Assert.assertEquals("/tmp/punctuation/bundle_manifest.json", resolved.bundleManifestPath);
        Assert.assertEquals("/tmp/punctuation/model.mobile.onnx", resolved.modelPath);
        Assert.assertEquals("/tmp/punctuation/tokenizer.encode.onnx", resolved.tokenizerEncodePath);
        Assert.assertEquals("/tmp/punctuation/tokenizer.decode.onnx", resolved.tokenizerDecodePath);
        Assert.assertEquals("/tmp/punctuation/tokenizer.to_model_id_map.json", resolved.tokenizerToModelIdMapPath);
        Assert.assertEquals("/tmp/punctuation/tokenizer.from_model_id_map.json", resolved.modelToTokenizerIdMapPath);
        Assert.assertNull(resolved.modelExternalDataPath);
        Assert.assertNull(resolved.ioContractPath);
    }

    @Test
    public void resolveModelPaths_preservesAiHubModelExternalDataAndIoContract() throws Exception {
        Map<String, String> artifactPaths = buildArtifactPaths();
        artifactPaths.put("model_external_data", "/tmp/punctuation/model.bin");
        artifactPaths.put("io_contract", "/tmp/punctuation/io_contract.json");
        ModelBundlePaths bundlePaths = new ModelBundlePaths(
                new File("runtime/punctuation/vpcd/precompiled_qnn_onnx"),
                "/tmp/punctuation/precompiled_qnn_onnx/bundle_manifest.json",
                buildManifest(),
                artifactPaths,
                AiHubIoContract.fromJson("{"
                        + "\"target_runtime\":\"precompiled_qnn_onnx\","
                        + "\"inputs\":[{\"name\":\"input_ids\",\"dtype\":\"int32\",\"source_dtype\":\"int64\"}],"
                        + "\"special_handling\":[\"truncate_64bit_io required\"]"
                        + "}")
        );

        PunctuationModelPathResolver.ResolvedModelPaths resolved = new PunctuationModelPathResolver(
                new PostProcessConfig.ModelConfig(
                        "tourmii/vietnamese-punc-cap-denorm-v1",
                        "models/punctuation/vpcd/precompiled_qnn_onnx",
                        "bundle_manifest.json",
                        "models/punctuation/vpcd/precompiled_qnn_onnx"
                ),
                () -> bundlePaths
        ).resolveModelPaths();

        Assert.assertEquals("/tmp/punctuation/model.bin", resolved.modelExternalDataPath);
        Assert.assertEquals("/tmp/punctuation/io_contract.json", resolved.ioContractPath);
        Assert.assertTrue(resolved.aiHubIoContract.requiresInt32Input("input_ids"));
    }

    private static ModelBundleManifest buildManifest() {
        JsonObject metadata = new JsonObject();
        metadata.addProperty("pad_token_id", 1);
        metadata.addProperty("eos_token_id", 2);
        metadata.addProperty("decoder_start_token_id", 2);
        metadata.addProperty("max_source_length", 1024);

        Map<String, String> artifacts = new LinkedHashMap<>();
        artifacts.put("model", "model.mobile.onnx");
        artifacts.put("tokenizer_encode", "tokenizer.encode.onnx");
        artifacts.put("tokenizer_decode", "tokenizer.decode.onnx");
        artifacts.put("tokenizer_to_model_id_map", "tokenizer.to_model_id_map.json");
        artifacts.put("model_to_tokenizer_id_map", "tokenizer.from_model_id_map.json");

        return new ModelBundleManifest(
                1,
                "vpcd",
                "bartpho-seq2seq",
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "vpcd_balanced",
                "models/punctuation/vpcd/vpcd_balanced",
                "text_seq2seq",
                artifacts,
                new LinkedHashMap<>(),
                metadata
        );
    }

    private static Map<String, String> buildArtifactPaths() {
        Map<String, String> artifactPaths = new LinkedHashMap<>();
        artifactPaths.put("model", "/tmp/punctuation/model.mobile.onnx");
        artifactPaths.put("tokenizer_encode", "/tmp/punctuation/tokenizer.encode.onnx");
        artifactPaths.put("tokenizer_decode", "/tmp/punctuation/tokenizer.decode.onnx");
        artifactPaths.put("tokenizer_to_model_id_map", "/tmp/punctuation/tokenizer.to_model_id_map.json");
        artifactPaths.put("model_to_tokenizer_id_map", "/tmp/punctuation/tokenizer.from_model_id_map.json");
        return artifactPaths;
    }
}
