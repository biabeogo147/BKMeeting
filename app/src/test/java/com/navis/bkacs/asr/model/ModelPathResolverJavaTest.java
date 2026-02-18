package com.navis.bkacs.asr.model;

import com.navis.bkacs.asr.api.RecognizerConfig;

import org.junit.Assert;
import org.junit.Test;

public class ModelPathResolverJavaTest {
    @Test
    public void buildAssetPathFollowsConfig() {
        RecognizerConfig.ModelConfig config = new RecognizerConfig.ModelConfig("speech.onnx", "assets_models", "models");

        String path = ModelPathResolver.buildAssetPath(config);

        Assert.assertEquals("assets_models/speech.onnx", path);
    }
}
