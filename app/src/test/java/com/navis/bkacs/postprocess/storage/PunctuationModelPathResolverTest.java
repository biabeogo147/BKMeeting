package com.navis.bkacs.postprocess.storage;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;

public class PunctuationModelPathResolverTest {
    @Test
    public void buildInstallStamp_includesBundleMetadata() {
        PostProcessConfig.ModelConfig modelConfig = new PostProcessConfig.ModelConfig(
                "punc/model",
                "models/punctuation/punc",
                "bundle_manifest.json",
                "models/punctuation/punc"
        );

        String stamp = PunctuationModelPathResolver.buildInstallStamp(123L, modelConfig);

        Assert.assertEquals(
                "123|punc/model|models/punctuation/punc|bundle_manifest.json|models/punctuation/punc",
                stamp
        );
    }
}