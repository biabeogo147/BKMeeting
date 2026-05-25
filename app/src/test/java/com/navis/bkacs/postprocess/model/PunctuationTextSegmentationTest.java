package com.navis.bkacs.postprocess.model;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class PunctuationTextSegmentationTest {
    @Test
    public void tailWindow_keepsPrefixAndReturnsLastTokens() {
        PunctuationTextSegmentation.TailWindowPlan plan =
                PunctuationTextSegmentation.tailWindow("mot hai ba bon nam", 3);

        Assert.assertEquals("mot hai", plan.prefixText);
        Assert.assertEquals("ba bon nam", plan.windowText);
        Assert.assertEquals("mot hai ba, bon nam.", plan.mergePromotedWindow("ba, bon nam."));
    }

    @Test
    public void overlapChunks_splitsInputWithDeterministicOverlap() {
        List<PunctuationTextSegmentation.ChunkPlan> chunks =
                PunctuationTextSegmentation.overlapChunks(
                        "mot hai ba bon nam sau bay tam chin",
                        4,
                        1
                );

        Assert.assertEquals(3, chunks.size());
        Assert.assertEquals("mot hai ba bon", chunks.get(0).windowText);
        Assert.assertEquals("bon nam sau bay", chunks.get(1).windowText);
        Assert.assertEquals("bay tam chin", chunks.get(2).windowText);
        Assert.assertEquals(0, chunks.get(0).overlapTokenCount);
        Assert.assertEquals(1, chunks.get(1).overlapTokenCount);
        Assert.assertEquals(1, chunks.get(2).overlapTokenCount);
    }

    @Test
    public void stitchChunkOutputs_deduplicatesOverlappedWordsIgnoringPunctuation() {
        List<PunctuationTextSegmentation.ChunkResult> results = List.of(
                new PunctuationTextSegmentation.ChunkResult("mot hai ba bon", "mot hai, ba bon.", 0),
                new PunctuationTextSegmentation.ChunkResult("bon nam sau bay", "bon nam, sau bay.", 1),
                new PunctuationTextSegmentation.ChunkResult("bay tam chin", "bay tam chin.", 1)
        );

        String merged = PunctuationTextSegmentation.stitchChunkOutputs(results);

        Assert.assertEquals("mot hai, ba bon. nam, sau bay. tam chin.", merged);
    }
}
