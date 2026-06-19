package com.navis.bkacs.modelbundle;

import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

public class ModelBundleAssetResolverTest {
    @Test
    public void resolve_copiesManifestAndArtifactsIntoLocalCache() throws Exception {
        File filesDir = Files.createTempDirectory("bundle-files").toFile();
        try {
            Map<String, byte[]> assets = buildAssetMap();
            ModelBundleConfig config = new ModelBundleConfig(
                    "zipformer/fp32",
                    "models/asr/zipformer/fp32",
                    "bundle_manifest.json",
                    "models/asr/zipformer/fp32"
            );

            ModelBundleAssetResolver resolver = new ModelBundleAssetResolver(
                    config,
                    assetPath -> openAsset(assets, assetPath),
                    filesDir,
                    () -> 123L
            );

            ModelBundlePaths paths = resolver.resolve();

            Assert.assertEquals("zipformer", paths.manifest.project);
            Assert.assertTrue(new File(paths.manifestPath).exists());
            Assert.assertTrue(new File(paths.requireArtifactPath("encoder")).exists());
            Assert.assertTrue(new File(paths.requireArtifactPath("decoder")).exists());
            Assert.assertTrue(new File(paths.requireArtifactPath("joiner")).exists());
            Assert.assertTrue(new File(paths.requireArtifactPath("tokens")).exists());
            Assert.assertFalse(new File(paths.localBundleDir, "sample_manifest.jsonl").exists());
            Assert.assertFalse(new File(paths.localBundleDir, "expected_outputs.jsonl").exists());
        } finally {
            deleteRecursively(filesDir);
        }
    }

    @Test
    public void resolve_stampChange_invalidatesStaleCache() throws Exception {
        File filesDir = Files.createTempDirectory("bundle-files-stamp").toFile();
        try {
            Map<String, byte[]> assets = buildAssetMap();
            ModelBundleConfig config = new ModelBundleConfig(
                    "zipformer/fp32",
                    "models/asr/zipformer/fp32",
                    "bundle_manifest.json",
                    "models/asr/zipformer/fp32"
            );

            ModelBundleAssetResolver firstResolver = new ModelBundleAssetResolver(
                    config,
                    assetPath -> openAsset(assets, assetPath),
                    filesDir,
                    () -> 123L
            );
            ModelBundlePaths firstPaths = firstResolver.resolve();
            File staleFile = new File(firstPaths.localBundleDir, "obsolete.tmp");
            Assert.assertTrue(staleFile.createNewFile());

            ModelBundleAssetResolver secondResolver = new ModelBundleAssetResolver(
                    config,
                    assetPath -> openAsset(assets, assetPath),
                    filesDir,
                    () -> 456L
            );
            ModelBundlePaths secondPaths = secondResolver.resolve();

            Assert.assertEquals(firstPaths.localBundleDir, secondPaths.localBundleDir);
            Assert.assertFalse(staleFile.exists());
            Assert.assertTrue(new File(secondPaths.requireArtifactPath("encoder")).exists());
        } finally {
            deleteRecursively(filesDir);
        }
    }

    @Test
    public void resolve_copiesModelExternalDataSidecarWhenPresent() throws Exception {
        File filesDir = Files.createTempDirectory("bundle-files-external-data").toFile();
        try {
            Map<String, byte[]> assets = buildPunctuationAssetMap();
            ModelBundleConfig config = new ModelBundleConfig(
                    "tourmii/vietnamese-punc-cap-denorm-v1",
                    "models/punctuation/vpcd/precompiled_qnn_onnx",
                    "bundle_manifest.json",
                    "models/punctuation/vpcd/precompiled_qnn_onnx"
            );

            ModelBundleAssetResolver resolver = new ModelBundleAssetResolver(
                    config,
                    assetPath -> openAsset(assets, assetPath),
                    filesDir,
                    () -> 123L
            );

            ModelBundlePaths paths = resolver.resolve();

            Assert.assertTrue(new File(paths.requireArtifactPath("model")).exists());
            Assert.assertTrue(
                    "Expected ONNX external-data sidecar to be copied beside model artifact",
                    new File(paths.localBundleDir, "model.bin").exists()
            );
        } finally {
            deleteRecursively(filesDir);
        }
    }

    private static Map<String, byte[]> buildAssetMap() {
        Map<String, byte[]> assets = new HashMap<>();
        assets.put(
                "models/asr/zipformer/fp32/bundle_manifest.json",
                ("{"
                        + "\"bundle_version\":1,"
                        + "\"project\":\"zipformer\","
                        + "\"model_family\":\"zipformer-rnnt\","
                        + "\"model_name\":\"zipformer/fp32\","
                        + "\"model_variant\":\"fp32\","
                        + "\"asset_namespace\":\"models/asr/zipformer/fp32\","
                        + "\"runtime_kind\":\"rnnt_greedy\","
                        + "\"artifacts\":{\"encoder\":\"encoder.onnx\",\"decoder\":\"decoder.onnx\",\"joiner\":\"joiner.onnx\",\"tokens\":\"tokens.txt\"},"
                        + "\"fixtures\":{\"sample_manifest\":\"sample_manifest.jsonl\",\"expected_outputs\":\"expected_outputs.jsonl\"},"
                        + "\"metadata\":{\"sample_rate\":16000}"
                        + "}")
                        .getBytes(StandardCharsets.UTF_8)
        );
        assets.put("models/asr/zipformer/fp32/encoder.onnx", new byte[]{1});
        assets.put("models/asr/zipformer/fp32/decoder.onnx", new byte[]{2});
        assets.put("models/asr/zipformer/fp32/joiner.onnx", new byte[]{3});
        assets.put("models/asr/zipformer/fp32/tokens.txt", "a 0\nb 1\n".getBytes(StandardCharsets.UTF_8));
        assets.put("models/asr/zipformer/fp32/sample_manifest.jsonl", "{}\n".getBytes(StandardCharsets.UTF_8));
        assets.put("models/asr/zipformer/fp32/expected_outputs.jsonl", "{}\n".getBytes(StandardCharsets.UTF_8));
        return assets;
    }

    private static Map<String, byte[]> buildPunctuationAssetMap() {
        Map<String, byte[]> assets = new HashMap<>();
        assets.put(
                "models/punctuation/vpcd/precompiled_qnn_onnx/bundle_manifest.json",
                ("{"
                        + "\"bundle_version\":1,"
                        + "\"project\":\"vpcd\","
                        + "\"model_family\":\"bartpho-seq2seq\","
                        + "\"model_name\":\"tourmii/vietnamese-punc-cap-denorm-v1\","
                        + "\"model_variant\":\"precompiled_qnn_onnx\","
                        + "\"asset_namespace\":\"models/punctuation/vpcd/precompiled_qnn_onnx\","
                        + "\"runtime_kind\":\"onnx\","
                        + "\"artifacts\":{\"model\":\"model.option1.qdq.onnx\",\"tokenizer_encode\":\"tokenizer.encode.onnx\",\"tokenizer_decode\":\"tokenizer.decode.onnx\",\"tokenizer_to_model_id_map\":\"tokenizer.to_model_id_map.json\",\"model_to_tokenizer_id_map\":\"tokenizer.from_model_id_map.json\",\"model_external_data\":\"model.bin\",\"io_contract\":\"io_contract.json\"},"
                        + "\"fixtures\":{\"golden_samples\":\"golden_samples.jsonl\"},"
                        + "\"metadata\":{\"max_source_length\":384,\"max_decode_length\":64}"
                        + "}")
                        .getBytes(StandardCharsets.UTF_8)
        );
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/model.option1.qdq.onnx", new byte[]{1});
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/model.bin", new byte[]{2});
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/io_contract.json", "{}".getBytes(StandardCharsets.UTF_8));
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/tokenizer.encode.onnx", new byte[]{3});
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/tokenizer.decode.onnx", new byte[]{4});
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/tokenizer.to_model_id_map.json", "{}".getBytes(StandardCharsets.UTF_8));
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/tokenizer.from_model_id_map.json", "{}".getBytes(StandardCharsets.UTF_8));
        assets.put("models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl", "{}\n".getBytes(StandardCharsets.UTF_8));
        return assets;
    }

    private static InputStream openAsset(Map<String, byte[]> assets, String assetPath) throws Exception {
        byte[] payload = assets.get(assetPath);
        if (payload == null) {
            throw new FileNotFoundException(assetPath);
        }
        return new ByteArrayInputStream(payload);
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
