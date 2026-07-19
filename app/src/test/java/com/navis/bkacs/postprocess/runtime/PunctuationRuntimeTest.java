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
    public void enabledRuntimeRejectsMissingProcessor() {
        PunctuationRuntime runtime = new PunctuationRuntime(
                context,
                new PostProcessConfig(
                        true,
                        24,
                        new PostProcessConfig.ModelConfig()
                ),
                config -> null
        );

        Assert.assertThrows(
                IllegalStateException.class,
                () -> runtime.process(
                        new DecodedTokensResult(
                                Collections.emptyList(),
                                "xin chao",
                                Collections.emptyList()
                        )
                )
        );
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
