package com.navis.bkacs.modelbundle;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ModelAssetsContractTest {
    @Test
    public void baselineModelAssetsContainOnlyActiveBundlesWithMatchingNamespaces() throws Exception {
        File assetsRoot = baselineAssetsRoot();

        assertBundle(
                assetsRoot,
                "models/asr/zipformer/fp32",
                "zipformer/fp32",
                "fp32"
        );
        assertBundle(
                assetsRoot,
                "models/asr/zipformer/precompiled_qnn_onnx",
                "zipformer/precompiled_qnn_onnx",
                "precompiled_qnn_onnx"
        );
        assertBundle(
                assetsRoot,
                "models/punctuation/vpcd/vpcd_balanced",
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "vpcd_balanced"
        );
        assertBundle(
                assetsRoot,
                "models/punctuation/vpcd/fp32",
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "fp32"
        );
        assertBundle(
                assetsRoot,
                "models/punctuation/vpcd/precompiled_qnn_onnx",
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "precompiled_qnn_onnx"
        );
        assertDirectoryNames(new File(assetsRoot, "models/asr"), "zipformer");
        assertDirectoryNames(new File(assetsRoot, "models/asr/zipformer"), "fp32", "precompiled_qnn_onnx");
        assertDirectoryNames(new File(assetsRoot, "models/punctuation/vpcd"), "fp32", "vpcd_balanced", "precompiled_qnn_onnx");
    }

    @Test
    public void vpcdGoldenSamples_arePinnedToUnicodeSourceOfTruth() throws Exception {
        File assetsRoot = baselineAssetsRoot();
        List<File> fixtureFiles = List.of(
                new File(assetsRoot, "models/punctuation/vpcd/vpcd_balanced/golden_samples.jsonl"),
                new File(assetsRoot, "models/punctuation/vpcd/fp32/golden_samples.jsonl"),
                new File(assetsRoot, "models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl"),
                new File(findRepoRoot(), "app/src/androidTest/assets/postprocess/punctuation/vpcd/golden_samples.jsonl")
        );

        for (File fixtureFile : fixtureFiles) {
            assertGoldenSamplesFile(fixtureFile);
        }
    }

    private static void assertDirectoryNames(File directory, String... expectedNames) {
        File[] children = directory.listFiles(File::isDirectory);
        Assert.assertNotNull("Missing directory: " + directory, children);
        Set<String> actual = new HashSet<>();
        for (File child : children) {
            actual.add(child.getName());
        }
        Assert.assertEquals(new HashSet<>(Arrays.asList(expectedNames)), actual);
    }

    private static void assertBundle(
            File assetsRoot,
            String namespace,
            String modelName,
            String modelVariant
    ) throws Exception {
        File bundleDir = new File(assetsRoot, namespace);
        File artifactManifest = new File(bundleDir, "artifact-manifest.json");
        File manifestFile = artifactManifest.isFile()
                ? artifactManifest
                : new File(bundleDir, "bundle_manifest.json");
        Assert.assertTrue("Missing manifest: " + manifestFile, manifestFile.isFile());

        ModelBundleManifest manifest = ModelBundleManifest.fromPath(manifestFile.getAbsolutePath());
        Assert.assertEquals(namespace, manifest.assetNamespace);
        Assert.assertEquals(modelName, manifest.modelName);
        Assert.assertEquals(modelVariant, manifest.modelVariant);
        for (Map.Entry<String, String> artifact : manifest.artifacts.entrySet()) {
            Assert.assertTrue(
                    "Missing artifact " + artifact.getKey() + " for " + namespace,
                    new File(bundleDir, artifact.getValue()).isFile()
            );
        }
    }

    private static void assertGoldenSamplesFile(File file) throws Exception {
        Assert.assertTrue("Missing golden samples file: " + file, file.isFile());
        String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
                .replace("\r\n", "\n")
                .trim();
        Assert.assertFalse("Expected non-empty golden samples in " + file, content.isEmpty());
        Assert.assertTrue("Expected sample-1 in " + file, content.contains("\"sample_id\": \"sample-1\""));
        Assert.assertTrue("Expected sample-10 in " + file, content.contains("\"sample_id\": \"sample-10\""));
        Assert.assertFalse("Expected readable Vietnamese text in " + file, content.startsWith("{\"raw_text\":\"h\\u00f4m nay"));
    }

    private static File baselineAssetsRoot() {
        File current = new File(System.getProperty("user.dir")).getAbsoluteFile();
        while (current != null) {
            File candidate = new File(current, "modelassets/src/main/assets");
            if (candidate.isDirectory()) {
                return candidate;
            }
            current = current.getParentFile();
        }
        throw new AssertionError("Cannot find BKMeeting modelassets from test working directory");
    }

    private static File findRepoRoot() {
        File current = new File(System.getProperty("user.dir")).getAbsoluteFile();
        while (current != null) {
            if (new File(current, "modelassets").isDirectory() && new File(current, "app").isDirectory()) {
                return current;
            }
            current = current.getParentFile();
        }
        throw new AssertionError("Cannot find BKMeeting repo root from test working directory");
    }
}
