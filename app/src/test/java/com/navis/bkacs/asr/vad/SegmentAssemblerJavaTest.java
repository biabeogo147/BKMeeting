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

    @Test
    public void snapshot_isUnmodifiable() {
        SegmentAssembler assembler = new SegmentAssembler();
        assembler.append(frameAt(0L));
        assembler.append(frameAt(20L));

        List<AudioFrame> snapshot = assembler.snapshot();

        // Attempting to modify the snapshot should throw
        try {
            snapshot.add(frameAt(40L));
            Assert.fail("Snapshot should be unmodifiable");
        } catch (UnsupportedOperationException e) {
            // Expected
        }

        // Original data should be intact
        Assert.assertEquals(2, assembler.snapshot().size());
    }

    @Test
    public void append_manyFrames_noFailure() {
        SegmentAssembler assembler = new SegmentAssembler();

        // Stress test: append 1000+ frames
        for (int i = 0; i < 1500; i++) {
            assembler.append(frameAt(i * 20L));
        }

        List<AudioFrame> snapshot = assembler.snapshot();
        Assert.assertEquals(1500, snapshot.size());

        // Verify order is maintained
        Assert.assertEquals(0L, snapshot.get(0).captureTimeMs);
        Assert.assertEquals(20L, snapshot.get(1).captureTimeMs);
        Assert.assertEquals(29980L, snapshot.get(1499).captureTimeMs);
    }

    @Test
    public void isEmpty_returnsTrueWhenEmpty() {
        SegmentAssembler assembler = new SegmentAssembler();
        Assert.assertTrue(assembler.isEmpty());

        assembler.append(frameAt(0L));
        Assert.assertFalse(assembler.isEmpty());

        assembler.clear();
        Assert.assertTrue(assembler.isEmpty());
    }

    @Test
    public void snapshot_returnsEmptyWhenEmpty() {
        SegmentAssembler assembler = new SegmentAssembler();
        List<AudioFrame> snapshot = assembler.snapshot();
        Assert.assertTrue(snapshot.isEmpty());
    }

    private AudioFrame frameAt(long timeMs) {
        return new AudioFrame(new short[320], 16000, 1, timeMs);
    }
}
