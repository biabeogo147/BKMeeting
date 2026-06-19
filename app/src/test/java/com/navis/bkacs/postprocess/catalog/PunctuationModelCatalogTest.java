package com.navis.bkacs.postprocess.catalog;

import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class PunctuationModelCatalogTest {
    @Test
    public void all_includesOnlyCpuAndPrecompiledOptions() {
        List<PunctuationModelCatalog.ModelOption> options = PunctuationModelCatalog.all();

        Assert.assertEquals(2, options.size());
        assertOption(
                options.get(0),
                "VPCD (CPU)",
                "models/punctuation/vpcd/vpcd_balanced"
        );
        assertOption(
                options.get(1),
                "VPCD (NPU)",
                "models/punctuation/vpcd/precompiled_qnn_onnx"
        );
    }

    @Test
    public void forTarget_hidesPrecompiledLaneOnEmulator() {
        List<PunctuationModelCatalog.ModelOption> options = PunctuationModelCatalog.forTarget(RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64);

        Assert.assertEquals(1, options.size());
        assertOption(
                options.get(0),
                "VPCD (CPU)",
                "models/punctuation/vpcd/vpcd_balanced"
        );
    }

    @Test
    public void requireNamespace_returnsNamedOption() {
        Assert.assertEquals(
                "VPCD (NPU)",
                PunctuationModelCatalog.requireNamespace("models/punctuation/vpcd/precompiled_qnn_onnx").displayName
        );
    }

    private static void assertOption(
            PunctuationModelCatalog.ModelOption option,
            String displayName,
            String bundleDir
    ) {
        PostProcessConfig.ModelConfig config = option.config;

        Assert.assertEquals(displayName, option.displayName);
        Assert.assertEquals("tourmii/vietnamese-punc-cap-denorm-v1", config.modelName);
        Assert.assertEquals(bundleDir, config.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.bundleManifestFileName);
        Assert.assertEquals(bundleDir, config.localModelSubdir);
    }
}
