package com.navis.bkacs.asr.catalog;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class AsrModelCatalogTest {
    @Test
    public void all_containsOnlyZipformerBundleBackedOptions() {
        List<AsrModelCatalog.ModelOption> options = AsrModelCatalog.all();

        Assert.assertEquals(2, options.size());
        assertOption(options.get(0), "zipformer/fp32", "models/asr/zipformer/fp32");
        assertOption(options.get(1), "zipformer/qnn_u16u8", "models/asr/zipformer/qnn_u16u8");
    }

    private static void assertOption(AsrModelCatalog.ModelOption option, String name, String namespace) {
        Assert.assertEquals(name, option.name);
        Assert.assertEquals(name, option.config.modelName);
        Assert.assertEquals(namespace, option.config.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", option.config.bundleManifestFileName);
        Assert.assertEquals(namespace, option.config.localModelSubdir);
        Assert.assertTrue(option.config.isBundleBacked());
    }
}
