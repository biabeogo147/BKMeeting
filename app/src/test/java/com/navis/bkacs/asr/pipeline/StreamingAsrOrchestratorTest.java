package com.navis.bkacs.asr.pipeline;

import org.junit.Assert;
import org.junit.Test;

public class StreamingAsrOrchestratorTest {
    @Test
    public void planPartialDispatch_runsInlineWhenCoalescingIsDisabled() {
        StreamingAsrOrchestrator.PartialDispatchAction action =
                StreamingAsrOrchestrator.planPartialDispatch(false, false, false);

        Assert.assertEquals(StreamingAsrOrchestrator.PartialDispatchAction.RUN_INLINE, action);
    }

    @Test
    public void planPartialDispatch_submitsAsyncWhenDecodeWorkerIsIdle() {
        StreamingAsrOrchestrator.PartialDispatchAction action =
                StreamingAsrOrchestrator.planPartialDispatch(true, false, false);

        Assert.assertEquals(StreamingAsrOrchestrator.PartialDispatchAction.SUBMIT_ASYNC, action);
    }

    @Test
    public void planPartialDispatch_queuesLatestWhenDecodeWorkerIsBusyWithoutPendingRequest() {
        StreamingAsrOrchestrator.PartialDispatchAction action =
                StreamingAsrOrchestrator.planPartialDispatch(true, true, false);

        Assert.assertEquals(StreamingAsrOrchestrator.PartialDispatchAction.QUEUE_LATEST, action);
    }

    @Test
    public void planPartialDispatch_replacesPendingWhenNewerRequestArrives() {
        StreamingAsrOrchestrator.PartialDispatchAction action =
                StreamingAsrOrchestrator.planPartialDispatch(true, true, true);

        Assert.assertEquals(StreamingAsrOrchestrator.PartialDispatchAction.REPLACE_PENDING, action);
    }

    @Test
    public void computeSamplePlaybackDelayMs_waitsUntilScheduledOffset() {
        Assert.assertEquals(0L, StreamingAsrOrchestrator.computeSamplePlaybackDelayMs(1_000L, 0L, 1_000L));
        Assert.assertEquals(150L, StreamingAsrOrchestrator.computeSamplePlaybackDelayMs(1_000L, 400L, 1_250L));
        Assert.assertEquals(0L, StreamingAsrOrchestrator.computeSamplePlaybackDelayMs(1_000L, 400L, 1_450L));
    }

    @Test
    public void awaitScheduledSampleTimeMs_sleepsUntilChunkReleaseTime() {
        FakeClock clock = new FakeClock(1_000L);

        long scheduledTimeMs = StreamingAsrOrchestrator.awaitScheduledSampleTimeMs(clock, 1_000L, 400L);

        Assert.assertEquals(1_400L, scheduledTimeMs);
        Assert.assertEquals(1_400L, clock.nowMs());
    }

    @Test
    public void awaitScheduledSampleTimeMs_keepsScheduledCapturePointWhenAlreadyLate() {
        FakeClock clock = new FakeClock(1_500L);

        long scheduledTimeMs = StreamingAsrOrchestrator.awaitScheduledSampleTimeMs(clock, 1_000L, 400L);

        Assert.assertEquals(1_400L, scheduledTimeMs);
        Assert.assertEquals(1_500L, clock.nowMs());
    }

    @Test
    public void awaitSampleCompletionMs_waitsUntilAudioTimelineEnds() {
        FakeClock clock = new FakeClock(2_000L);

        StreamingAsrOrchestrator.awaitSampleCompletionMs(clock, 2_000L, 650L);

        Assert.assertEquals(2_650L, clock.nowMs());
    }

    @Test
    public void shouldSurfaceDecodeFailureToUi_onlyWhenTerminalRunNeverProducedTranscript() {
        Assert.assertTrue(StreamingAsrOrchestrator.shouldSurfaceDecodeFailureToUi(true, false));
        Assert.assertFalse(StreamingAsrOrchestrator.shouldSurfaceDecodeFailureToUi(false, false));
        Assert.assertFalse(StreamingAsrOrchestrator.shouldSurfaceDecodeFailureToUi(true, true));
    }

    @Test
    public void shouldRetryStagnantSamplePartial_retriesDuplicateSamplePrefix() {
        Assert.assertTrue(StreamingAsrOrchestrator.shouldRetryStagnantSamplePartial(
                true,
                "xin chao cac ban",
                4,
                "xin chao cac ban",
                4
        ));
    }

    @Test
    public void shouldRetryStagnantSamplePartial_keepsLivePathUnchanged() {
        Assert.assertFalse(StreamingAsrOrchestrator.shouldRetryStagnantSamplePartial(
                false,
                "xin chao cac ban",
                4,
                "xin chao cac ban",
                4
        ));
    }

    @Test
    public void shouldSuppressDuplicateSamplePartial_hidesUnchangedRetryResult() {
        Assert.assertTrue(StreamingAsrOrchestrator.shouldSuppressDuplicateSamplePartial(
                true,
                "xin chao cac ban",
                "xin chao cac ban"
        ));
        Assert.assertFalse(StreamingAsrOrchestrator.shouldSuppressDuplicateSamplePartial(
                true,
                "xin chao cac ban",
                "xin chao cac ban toi la navis"
        ));
    }

    private static final class FakeClock implements StreamingAsrOrchestrator.MonotonicClock {
        private long nowMs;

        FakeClock(long nowMs) {
            this.nowMs = nowMs;
        }

        @Override
        public long nowMs() {
            return nowMs;
        }

        @Override
        public void sleepMs(long durationMs) {
            nowMs += Math.max(0L, durationMs);
        }
    }
}
