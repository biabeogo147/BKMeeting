package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.RecognizerConfig;

import org.junit.Assert;
import org.junit.Test;

public class ModelPathResolverJavaTest {
    @Test
    public void buildAssetPathFollowsConfig() {
        RecognizerConfig.ModelConfig config = new RecognizerConfig.ModelConfig(
                "zipformer/fp32",
                "zipformer",
                "encoder.onnx",
                "decoder.onnx",
                "joiner.onnx",
                "bpe.model",
                "models"
        );

        String path = ModelPathResolver.buildAssetPath(config.assetsModelDir, config.encoderFileName);

        Assert.assertEquals("zipformer/encoder.onnx", path);
    }
}
