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
        Assert.assertEquals("vietnamese-punc-cap-denorm-v1", config.model.assetsModelDir);
        Assert.assertEquals("onnx/model.fp32.onnx", config.model.modelFileName);
        Assert.assertEquals("sentencepiece.bpe.model", config.model.tokenizerFileName);
        Assert.assertEquals("config.json", config.model.configFileName);
        Assert.assertEquals("models/punctuation/vietnamese-punc-cap-denorm-v1", config.model.localModelSubdir);
    }

    @Test
    public void customValues_preserved() {
        PostProcessConfig config = new PostProcessConfig(
                false,
                12,
                new PostProcessConfig.ModelConfig(
                        "punc/model",
                        "punctuation/punc",
                        "punc.onnx",
                        "tok.json",
                        "cfg.json",
                        "models/punctuation/punc"
                )
        );

        Assert.assertFalse(config.enabled);
        Assert.assertEquals(12, config.windowTokenCount);
        Assert.assertEquals("punc/model", config.model.modelName);
        Assert.assertEquals("punctuation/punc", config.model.assetsModelDir);
        Assert.assertEquals("punc.onnx", config.model.modelFileName);
        Assert.assertEquals("tok.json", config.model.tokenizerFileName);
        Assert.assertEquals("cfg.json", config.model.configFileName);
        Assert.assertEquals("models/punctuation/punc", config.model.localModelSubdir);
    }
}
