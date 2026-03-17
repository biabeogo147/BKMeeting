package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.storage.ModelPathResolver;

import org.junit.Assert;
import org.junit.Test;

public class ModelPathResolverJavaTest {
    @Test
    public void buildAssetPathFollowsConfig() {
        AsrConfig.ModelConfig config = new AsrConfig.ModelConfig(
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
