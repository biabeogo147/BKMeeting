package com.navis.bkacs.asr.perf;

import org.junit.Assert;
import org.junit.Test;

public class StreamingPerfTrackerTest {

    @Test
    public void snapshot_computesElapsedMetricsFromRecordedEvents() {
        StreamingPerfTracker tracker = new StreamingPerfTracker("sample-run");
        tracker.markRunStarted(1_000L);
        tracker.recordMeaningfulPartial(1_250L, 80L, 32, 8, 8);
        tracker.recordFinalResult(1_900L, 120L, 40, 10, 10);
        tracker.markStopped(2_000L);

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(250L, snapshot.getTtfpMs());
        Assert.assertEquals(900L, snapshot.getFinalMs());
        Assert.assertEquals(1_000L, snapshot.getStoppedMs());
        Assert.assertEquals(1, snapshot.meaningfulPartialCount);
        Assert.assertEquals(72L, snapshot.cumulativeEncoderFrames);
        Assert.assertEquals(18L, snapshot.cumulativeValidEncoderSteps);
        Assert.assertEquals(18L, snapshot.cumulativeDecodeSteps);
    }

    @Test
    public void publishLatest_makesSnapshotVisibleToInstrumentationAndScripts() {
        StreamingPerfTracker.clearLatestSnapshot();
        StreamingPerfTracker tracker = new StreamingPerfTracker("publish-test");
        tracker.markRunStarted(100L);
        tracker.markStopped(200L);
        tracker.publishLatest();

        StreamingPerfSnapshot snapshot = StreamingPerfTracker.getLatestSnapshot();
        Assert.assertNotNull(snapshot);
        Assert.assertEquals("publish-test", snapshot.runLabel);
        Assert.assertEquals(100L, snapshot.getStoppedMs());
    }

    @Test
    public void snapshot_capturesIncrementalPartialCounters() {
        StreamingPerfTracker tracker = new StreamingPerfTracker("phase2");
        tracker.recordPartialReuseHit();
        tracker.recordPartialResume(48L);
        tracker.recordPartialFullDecodeFallback();

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(1, snapshot.partialReuseHitCount);
        Assert.assertEquals(1, snapshot.partialResumeCount);
        Assert.assertEquals(1, snapshot.partialFullDecodeFallbackCount);
        Assert.assertEquals(48L, snapshot.resumedDecodeStepsSavedEstimate);
    }

    @Test
    public void snapshot_capturesFirstMeaningfulPartialMetrics() {
        StreamingPerfTracker tracker = new StreamingPerfTracker("phase3");
        tracker.recordFirstMeaningfulPartialMetrics(61L, 42L, 7, 7);
        tracker.recordFirstMeaningfulPartialMetrics(99L, 88L, 11, 11);

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(61L, snapshot.firstPartialTotalMs);
        Assert.assertEquals(42L, snapshot.firstPartialDecodeSteps);
        Assert.assertEquals(7, snapshot.firstPartialDecoderSessionRuns);
        Assert.assertEquals(7, snapshot.firstPartialJoinerSessionRuns);
    }

    @Test
    public void snapshot_capturesPhase4BacklogAndCoalescingMetrics() {
        StreamingPerfTracker tracker = new StreamingPerfTracker("phase4");
        tracker.recordPartialDecodeBacklogDepth(1);
        tracker.recordPartialDecodeBacklogDepth(2);
        tracker.recordPartialDecodeCoalesced();
        tracker.recordPartialDecodeCoalesced();

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(2, snapshot.partialDecodeBacklogMax);
        Assert.assertEquals(2, snapshot.partialDecodeCoalescedCount);
    }
}
