package com.navis.bkacs.postprocess.runtime;

import android.content.Context;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

import java.util.Collections;

public class PunctuationRuntimeTest {
    private Context context;

    @Before
    public void setUp() {
        context = Mockito.mock(Context.class);
        Mockito.when(context.getApplicationContext()).thenReturn(context);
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
        PunctuationProcessor first = Mockito.mock(PunctuationProcessor.class);
        PunctuationProcessor second = Mockito.mock(PunctuationProcessor.class);
        Mockito.when(second.process(Mockito.any())).thenReturn("second");
        PunctuationProcessor[] processors = new PunctuationProcessor[]{first, second};
        int[] index = new int[]{0};

        PunctuationRuntime runtime = new PunctuationRuntime(
                context,
                new PostProcessConfig(),
                config -> processors[Math.min(index[0]++, processors.length - 1)]
        );

        runtime.updateModel(new PostProcessConfig.ModelConfig(
                "other",
                "models/punctuation/other",
                "bundle_manifest.json",
                "models/punctuation/other",
                false
        ));

        String text = runtime.process(new DecodedTokensResult(Collections.emptyList(), "du lieu goc", Collections.emptyList()));

        Mockito.verify(first).release();
        Assert.assertEquals("second", text);
    }

    @Test
    public void fastPromotePath_delegatesToProcessorFastCandidateAndFullRefine() {
        PunctuationProcessor processor = Mockito.mock(PunctuationProcessor.class);
        Mockito.when(processor.processFastPromoteCandidate(Mockito.any())).thenReturn("fast");
        Mockito.when(processor.processFullTranscript(Mockito.any())).thenReturn("refined");
        Mockito.when(processor.requiresFastPromoteRefinement(Mockito.any())).thenReturn(true);

        PunctuationRuntime runtime = new PunctuationRuntime(
                context,
                new PostProcessConfig(),
                config -> processor
        );
        DecodedTokensResult decodedTokens =
                new DecodedTokensResult(Collections.emptyList(), "du lieu goc", Collections.emptyList());

        Assert.assertEquals("fast", runtime.processFastPromoteCandidate(decodedTokens));
        Assert.assertTrue(runtime.requiresFastPromoteRefinement(decodedTokens));
        Assert.assertEquals("refined", runtime.processFullTranscript(decodedTokens));
    }
}
