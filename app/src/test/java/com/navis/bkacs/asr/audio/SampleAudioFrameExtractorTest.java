package com.navis.bkacs.asr.audio;

import org.junit.Assert;
import org.junit.Test;

public class SampleAudioFrameExtractorTest {
    @Test
    public void buildSampleSequence_assignsChunkOffsetsAndDuration() {
        short[] samples = new short[450];

        SampleAudioFrameExtractor.SampleSequence sequence =
                SampleAudioFrameExtractor.buildSampleSequence(samples, 1_000, 200);

        Assert.assertEquals(1_000, sequence.sampleRate);
        Assert.assertEquals(1, sequence.channels);
        Assert.assertEquals(450L, sequence.durationMs);
        Assert.assertEquals(3, sequence.chunks.size());
        Assert.assertEquals(0L, sequence.chunks.get(0).sampleOffsetMs);
        Assert.assertEquals(200L, sequence.chunks.get(1).sampleOffsetMs);
        Assert.assertEquals(400L, sequence.chunks.get(2).sampleOffsetMs);
        Assert.assertEquals(200, sequence.chunks.get(0).samples.length);
        Assert.assertEquals(200, sequence.chunks.get(1).samples.length);
        Assert.assertEquals(50, sequence.chunks.get(2).samples.length);
    }
}
