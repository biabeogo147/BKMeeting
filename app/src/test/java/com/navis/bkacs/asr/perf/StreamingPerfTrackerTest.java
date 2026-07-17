package com.navis.bkacs.asr.perf;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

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
        StreamingPerfTracker tracker = new StreamingPerfTracker("incremental-partial-decode");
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
        StreamingPerfTracker tracker = new StreamingPerfTracker("partial-decode-policy");
        tracker.recordFirstMeaningfulPartialMetrics(61L, 42L, 7, 7);
        tracker.recordFirstMeaningfulPartialMetrics(99L, 88L, 11, 11);

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(61L, snapshot.firstPartialTotalMs);
        Assert.assertEquals(42L, snapshot.firstPartialDecodeSteps);
        Assert.assertEquals(7, snapshot.firstPartialDecoderSessionRuns);
        Assert.assertEquals(7, snapshot.firstPartialJoinerSessionRuns);
    }

    @Test
    public void snapshot_capturesPartialDecodeBacklogAndCoalescingMetrics() {
        StreamingPerfTracker tracker = new StreamingPerfTracker("partial-decode-coalescing");
        tracker.recordPartialDecodeBacklogDepth(1);
        tracker.recordPartialDecodeBacklogDepth(2);
        tracker.recordPartialDecodeCoalesced();
        tracker.recordPartialDecodeCoalesced();

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(2, snapshot.partialDecodeBacklogMax);
        Assert.assertEquals(2, snapshot.partialDecodeCoalescedCount);
    }

    @Test
    public void snapshot_capturesCopyAndExtractMetrics() throws Exception {
        StreamingPerfTracker tracker = new StreamingPerfTracker("buffer-copy-reduction");
        invokeTracker(tracker, "addAudioChunkCopyMs", 3.5d);
        invokeTracker(tracker, "recordFeatureExtract", 12.25d, 4);
        invokeTracker(tracker, "recordFeatureExtract", 7.75d, 3);

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(3.5d, readDoubleField(snapshot, "audioChunkCopyMsTotal"), 0.0001d);
        Assert.assertEquals(20.0d, readDoubleField(snapshot, "featureExtractMsTotal"), 0.0001d);
        Assert.assertEquals(2, readIntField(snapshot, "featureExtractCallCount"));
    }

    @Test
    public void snapshot_capturesRawFinalAndPromotionMetrics() throws Exception {
        StreamingPerfTracker tracker = new StreamingPerfTracker("asynchronous-final-punctuation");
        tracker.markRunStarted(1_000L);
        invokeTracker(tracker, "recordSampleDuration", 400L);
        invokeTracker(tracker, "recordRawFinalVisible", 1_450L, 90L);
        invokeTracker(tracker, "recordPunctuationPromotionStarted", 1_460L);
        invokeTracker(tracker, "recordPunctuatedFinalVisible", 1_720L, 260L, true);
        invokeTracker(tracker, "recordPunctuatedFinalVisible", 1_750L, 120L, false);

        StreamingPerfSnapshot snapshot = tracker.snapshot();

        Assert.assertEquals(450L, readLongField(snapshot, "rawFinalVisibleMs"));
        Assert.assertEquals(90L, readLongField(snapshot, "rawFinalTotalMs"));
        Assert.assertEquals(460L, readLongField(snapshot, "punctuationStartedMs"));
        Assert.assertEquals(720L, readLongField(snapshot, "punctuatedFinalVisibleMs"));
        Assert.assertEquals(120L, readLongField(snapshot, "punctuationPromotionMs"));
        Assert.assertEquals(400L, readLongField(snapshot, "sampleDurationMs"));
        Assert.assertEquals(50L, readLongField(snapshot, "rawFinalLagAfterAudioMs"));
        Assert.assertEquals(320L, readLongField(snapshot, "punctuatedFinalLagAfterAudioMs"));
        Assert.assertEquals(1, readIntField(snapshot, "finalPromotionChangedTextCount"));
        Assert.assertEquals(1, readIntField(snapshot, "finalPromotionNoopCount"));
    }

    private static void invokeTracker(StreamingPerfTracker tracker, String methodName, Object... args) throws Exception {
        Class<?>[] parameterTypes = new Class<?>[args.length];
        for (int index = 0; index < args.length; index++) {
            Object value = args[index];
            if (value instanceof Double) {
                parameterTypes[index] = double.class;
            } else if (value instanceof Long) {
                parameterTypes[index] = long.class;
            } else if (value instanceof Boolean) {
                parameterTypes[index] = boolean.class;
            } else if (value instanceof Integer) {
                parameterTypes[index] = int.class;
            } else {
                parameterTypes[index] = value.getClass();
            }
        }
        Method method = StreamingPerfTracker.class.getDeclaredMethod(methodName, parameterTypes);
        method.setAccessible(true);
        method.invoke(tracker, args);
    }

    private static double readDoubleField(StreamingPerfSnapshot snapshot, String fieldName) throws Exception {
        Field field = StreamingPerfSnapshot.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getDouble(snapshot);
    }

    private static int readIntField(StreamingPerfSnapshot snapshot, String fieldName) throws Exception {
        Field field = StreamingPerfSnapshot.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getInt(snapshot);
    }

    private static long readLongField(StreamingPerfSnapshot snapshot, String fieldName) throws Exception {
        Field field = StreamingPerfSnapshot.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getLong(snapshot);
    }
}
