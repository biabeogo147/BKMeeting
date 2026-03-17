package com.navis.bkacs.postprocess.api;

import org.junit.Assert;
import org.junit.Test;

public class PostProcessConfigTest {
    @Test
    public void defaults_areExpected() {
        PostProcessConfig config = new PostProcessConfig();

        Assert.assertTrue(config.enabled);
        Assert.assertEquals(24, config.windowTokenCount);
        Assert.assertEquals("dragonSwing/vibert-capu", config.model.modelName);
        Assert.assertEquals("assets://vibert-capu", config.model.localPath);
    }

    @Test
    public void customValues_preserved() {
        PostProcessConfig config = new PostProcessConfig(
                false,
                12,
                new PostProcessConfig.ModelConfig("punc/model", "assets://punc")
        );

        Assert.assertFalse(config.enabled);
        Assert.assertEquals(12, config.windowTokenCount);
        Assert.assertEquals("punc/model", config.model.modelName);
        Assert.assertEquals("assets://punc", config.model.localPath);
    }
}
