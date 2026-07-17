package com.navis.bkacs.asr.catalog;

import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class AsrModelCatalogTest {
    @Test
    public void all_containsOnlyZipformerBundleBackedOptions() {
        List<AsrModelCatalog.ModelOption> options = AsrModelCatalog.all();

        Assert.assertEquals(2, options.size());
        assertOption(options.get(0), "Zipformer (CPU)", "zipformer/fp32", "models/asr/zipformer/fp32", "bundle_manifest.json");
        assertOption(options.get(1), "Zipformer (NPU encoder + CPU decoder/joiner)", "zipformer/precompiled_qnn_onnx", "models/asr/zipformer/precompiled_qnn_onnx", "artifact-manifest.json");
    }

    @Test
    public void forTarget_hidesPrecompiledLaneOnEmulator() {
        List<AsrModelCatalog.ModelOption> options = AsrModelCatalog.forTarget(RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64);

        Assert.assertEquals(1, options.size());
        assertOption(options.get(0), "Zipformer (CPU)", "zipformer/fp32", "models/asr/zipformer/fp32", "bundle_manifest.json");
    }

    @Test
    public void require_returnsNamedOption() {
        Assert.assertEquals(
                "models/asr/zipformer/precompiled_qnn_onnx",
                AsrModelCatalog.require("zipformer/precompiled_qnn_onnx").config.assetsBundleDir
        );
    }

    private static void assertOption(AsrModelCatalog.ModelOption option, String displayName, String name, String namespace, String manifestName) {
        Assert.assertEquals(displayName, option.displayName);
        Assert.assertEquals(displayName, option.toString());
        Assert.assertEquals(name, option.name);
        Assert.assertEquals(name, option.config.modelName);
        Assert.assertEquals(namespace, option.config.assetsBundleDir);
        Assert.assertEquals(manifestName, option.config.bundleManifestFileName);
        Assert.assertEquals(namespace, option.config.localModelSubdir);
        Assert.assertTrue(option.config.isBundleBacked());
    }
}
