package com.navis.bkacs.postprocess.api;

import org.junit.Assert;
import org.junit.Test;

import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.RuntimeConfig;

public class PostProcessConfigTest {
    @Test
    public void defaults_areExpected() {
        PostProcessConfig config = new PostProcessConfig();

        Assert.assertTrue(config.enabled);
        Assert.assertEquals(24, config.windowTokenCount);
        Assert.assertEquals("tourmii/vietnamese-punc-cap-denorm-v1", config.model.modelName);
        Assert.assertEquals("models/punctuation/vpcd/vpcd_balanced", config.model.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.model.bundleManifestFileName);
        Assert.assertEquals("models/punctuation/vpcd/vpcd_balanced", config.model.localModelSubdir);
        Assert.assertFalse(config.model.isRealtime);
        Assert.assertEquals(ExecutionMode.CPU_ONLY, config.runtime.executionMode);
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
                ),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "burst", true)
        );

        Assert.assertFalse(config.enabled);
        Assert.assertEquals(12, config.windowTokenCount);
        Assert.assertEquals("punc/model", config.model.modelName);
        Assert.assertEquals("models/punctuation/punc", config.model.assetsBundleDir);
        Assert.assertEquals("bundle_manifest.json", config.model.bundleManifestFileName);
        Assert.assertEquals("models/punctuation/punc", config.model.localModelSubdir);
        Assert.assertTrue(config.model.isRealtime);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, config.runtime.executionMode);
        Assert.assertEquals("burst", config.runtime.htpPerformanceMode);
    }
}
