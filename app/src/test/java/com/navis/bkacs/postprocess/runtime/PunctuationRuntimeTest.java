package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;

public class PunctuationRuntimeTest {
    @Test
    public void assetBackedRuntime_passthroughsRawTextWhilePlaceholder() {
        PunctuationRuntime runtime = new PunctuationRuntime(
                new PostProcessConfig(
                        true,
                        24,
                        new PostProcessConfig.ModelConfig("tourmii/vietnamese-punc-cap-denorm-v1", "assets://vietnamese-punc-cap-denorm-v1")
                )
        );

        String text = runtime.process(new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList()));

        Assert.assertEquals("xin chao", text);
    }

    @Test
    public void updateModel_switchesToNewModelWithoutChangingRawTextFallback() {
        PunctuationRuntime runtime = new PunctuationRuntime(new PostProcessConfig());
        runtime.updateModel(new PostProcessConfig.ModelConfig("other", "assets://other"));

        String text = runtime.process(new DecodedTokensResult(Collections.emptyList(), "du lieu goc", Collections.emptyList()));

        Assert.assertEquals("du lieu goc", text);
    }
}
