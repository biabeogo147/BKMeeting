package com.navis.bkacs.postprocess.runtime;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class PunctuationRuntimeTest {
    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
    }

    @Test
    public void fallbackProcessor_returnsRawTextWhenAssetModelCannotBeLoaded() {
        PunctuationRuntime runtime = new PunctuationRuntime(
                context,
                new PostProcessConfig(
                        true,
                        24,
                        new PostProcessConfig.ModelConfig()
                )
        );

        String text = runtime.process(new DecodedTokensResult(Collections.emptyList(), "xin chao", Collections.emptyList()));

        Assert.assertEquals("xin chao", text);
    }

    @Test
    public void disabledPostProcess_returnsRawText() {
        PunctuationRuntime runtime = new PunctuationRuntime(
                context,
                new PostProcessConfig(false, 24, new PostProcessConfig.ModelConfig())
        );

        String text = runtime.process(new DecodedTokensResult(Collections.emptyList(), "du lieu goc", Collections.emptyList()));

        Assert.assertEquals("du lieu goc", text);
    }

    @Test
    public void updateModel_releasesPreviousProcessorAndUsesNewOne() {
        TrackingProcessor first = new TrackingProcessor("first");
        TrackingProcessor second = new TrackingProcessor("second");
        PunctuationProcessor[] processors = new PunctuationProcessor[]{first, second};
        int[] index = new int[]{0};

        PunctuationRuntime runtime = new PunctuationRuntime(
                context,
                new PostProcessConfig(),
                config -> processors[Math.min(index[0]++, processors.length - 1)]
        );

        runtime.updateModel(new PostProcessConfig.ModelConfig(
                "other",
                "vietnamese-punc-cap-denorm-v1",
                "onnx/model.int8.onnx",
                "sentencepiece.bpe.model",
                "config.json",
                "models/punctuation/other"
        ));

        String text = runtime.process(new DecodedTokensResult(Collections.emptyList(), "du lieu goc", Collections.emptyList()));

        Assert.assertTrue(first.released);
        Assert.assertEquals("second", text);
    }

    private static final class TrackingProcessor extends PunctuationProcessor {
        private final String value;
        private boolean released;

        private TrackingProcessor(String value) {
            super();
            this.value = value;
        }

        @Override
        public String process(DecodedTokensResult decodedTokens) {
            return value;
        }

        @Override
        public void release() {
            released = true;
        }
    }
}
