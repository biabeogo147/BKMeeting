package com.navis.bkacs.asr.vad;

import com.navis.bkacs.asr.audio.AudioFrame;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class SegmentAssemblerJavaTest {
    @Test
    public void appendAndSnapshotKeepOrder() {
        SegmentAssembler assembler = new SegmentAssembler();
        assembler.append(frameAt(0L));
        assembler.append(frameAt(20L));

        List<AudioFrame> snapshot = assembler.snapshot();
        Assert.assertEquals(2, snapshot.size());
        Assert.assertEquals(0L, snapshot.get(0).captureTimeMs);
        Assert.assertEquals(20L, snapshot.get(1).captureTimeMs);
    }

    @Test
    public void clearEmptiesData() {
        SegmentAssembler assembler = new SegmentAssembler();
        assembler.append(frameAt(0L));

        assembler.clear();

        Assert.assertTrue(assembler.isEmpty());
    }

    private AudioFrame frameAt(long timeMs) {
        return new AudioFrame(new short[320], 16000, 1, timeMs);
    }
}
