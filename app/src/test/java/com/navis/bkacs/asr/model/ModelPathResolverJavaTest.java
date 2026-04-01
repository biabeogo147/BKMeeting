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
                "models/asr/zipformer/fp32",
                "encoder.onnx",
                "decoder.onnx",
                "joiner.onnx",
                "tokens.txt",
                "models/asr/zipformer/fp32"
        );

        String path = ModelPathResolver.buildAssetPath(config.assetsModelDir, config.encoderFileName);

        Assert.assertEquals("models/asr/zipformer/fp32/encoder.onnx", path);
    }

    @Test
    public void installStampChangesWhenModelIdentityChanges() {
        AsrConfig.ModelConfig config = new AsrConfig.ModelConfig(
                "zipformer/fp32",
                "models/asr/zipformer/fp32",
                "encoder.onnx",
                "decoder.onnx",
                "joiner.onnx",
                "tokens.txt",
                "models/asr/zipformer/fp32"
        );

        String initial = ModelPathResolver.buildInstallStamp(100L, config);
        String afterBuildUpdate = ModelPathResolver.buildInstallStamp(200L, config);
        String afterModelUpdate = ModelPathResolver.buildInstallStamp(
                100L,
                new AsrConfig.ModelConfig(
                        "zipformer/int8",
                        "models/asr/zipformer/int8",
                        "encoder.int8.onnx",
                        "decoder.int8.onnx",
                        "joiner.int8.onnx",
                        "tokens.txt",
                        "models/asr/zipformer/int8"
                )
        );

        Assert.assertNotEquals(initial, afterBuildUpdate);
        Assert.assertNotEquals(initial, afterModelUpdate);
    }
}
