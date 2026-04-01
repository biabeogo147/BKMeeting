package com.navis.bkacs.postprocess.api;

import org.junit.Assert;
import org.junit.Test;

public class PostProcessConfigTest {
    @Test
    public void defaults_areExpected() {
        PostProcessConfig config = new PostProcessConfig();

        Assert.assertTrue(config.enabled);
        Assert.assertEquals(24, config.windowTokenCount);
        Assert.assertEquals("tourmii/vietnamese-punc-cap-denorm-v1", config.model.modelName);
        Assert.assertEquals("models/punctuation/vpcd", config.model.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.model.bundleManifestFileName);
        Assert.assertEquals("models/punctuation/vpcd", config.model.localModelSubdir);
        Assert.assertFalse(config.model.isRealtime);
    }

    @Test
    public void customValues_preserved() {
        PostProcessConfig config = new PostProcessConfig(
                false,
                12,
                new PostProcessConfig.ModelConfig(
                        "punc/model",
                        "models/punctuation/punc",
                        "bundle_manifest.json",
                        "models/punctuation/punc",
                        true
                )
        );

        Assert.assertFalse(config.enabled);
        Assert.assertEquals(12, config.windowTokenCount);
        Assert.assertEquals("punc/model", config.model.modelName);
        Assert.assertEquals("models/punctuation/punc", config.model.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.model.bundleManifestFileName);
        Assert.assertEquals("models/punctuation/punc", config.model.localModelSubdir);
        Assert.assertTrue(config.model.isRealtime);
    }
}
