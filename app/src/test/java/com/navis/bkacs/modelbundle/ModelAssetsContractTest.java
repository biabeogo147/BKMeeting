package com.navis.bkacs.modelbundle;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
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
                "vpcd_balanced_fixed_1024x128"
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
}
