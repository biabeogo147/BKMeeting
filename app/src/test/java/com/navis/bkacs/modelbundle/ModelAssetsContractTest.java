package com.navis.bkacs.modelbundle;

import org.junit.Assert;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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
                "models/asr/zipformer/qnn_u16u8",
                "zipformer/qnn_u16u8",
                "qnn_u16u8"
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
                "models/punctuation/vpcd/qnn_fixed_1024x128",
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "vpcd-a4-384x64-l1"
        );
        assertBundle(
                assetsRoot,
                "models/punctuation/vpcd/precompiled_qnn_onnx",
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "precompiled_qnn_onnx"
        );
        assertDirectoryNames(new File(assetsRoot, "models/asr"), "zipformer");
        assertDirectoryNames(new File(assetsRoot, "models/asr/zipformer"), "fp32", "qnn_u16u8", "precompiled_qnn_onnx");
        assertDirectoryNames(new File(assetsRoot, "models/punctuation/vpcd"), "vpcd_balanced", "qnn_fixed_1024x128", "precompiled_qnn_onnx");
    }

    @Test
    public void vpcdGoldenSamples_arePinnedToUnicodeSourceOfTruth() throws Exception {
        File assetsRoot = baselineAssetsRoot();
        List<File> fixtureFiles = List.of(
                new File(assetsRoot, "models/punctuation/vpcd/vpcd_balanced/golden_samples.jsonl"),
                new File(assetsRoot, "models/punctuation/vpcd/qnn_fixed_1024x128/golden_samples.jsonl"),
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
        File manifestFile = new File(bundleDir, "bundle_manifest.json");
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
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)
        )) {
            String first = reader.readLine();
            String second = reader.readLine();
            Assert.assertNull("Expected exactly two VPCD golden samples in " + file, reader.readLine());
            Assert.assertEquals(
                    "{\"raw_text\":\"h\\u00f4m nay l\\u00e0 bu\\u1ed5i nh\\u1eadm ch\\u1ee9c c\\u1ee7a t\\u00f4i ph\\u01b0\\u1edbc th\\u00e0nh\",\"input_ids\":[0,799,177,9,847,559,2306,115,7,80,1386,1338,58,2],\"expected_output\":\"H\\u00f4m nay l\\u00e0 bu\\u1ed5i nh\\u1eadm ch\\u1ee9c c\\u1ee7a t\\u00f4i - Ph\\u01b0\\u1edbc Th\\u00e0nh.\"}",
                    first
            );
            Assert.assertEquals(
                    "{\"raw_text\":\"ch\\u00e0o c\\u00e1c b\\u1ea1n h\\u00f4m nay ch\\u00fang ta c\\u00f9ng nhau \\u0111\\u1ebfn v\\u1edbi b\\u00e0i h\\u1ecdc deep learning ph\\u1ea7n s\\u1ed1 m\\u01b0\\u1eddi ba\",\"input_ids\":[0,1740,10,144,799,177,248,336,120,383,30,15,635,71,19466,18436,221,52,3125,712,2],\"expected_output\":\"Ch\\u00e0o c\\u00e1c b\\u1ea1n, h\\u00f4m nay ch\\u00fang ta c\\u00f9ng nhau \\u0111\\u1ebfn v\\u1edbi b\\u00e0i h\\u1ecdc Deep Learning ph\\u1ea7n s\\u1ed1 13.\"}",
                    second
            );
        }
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
