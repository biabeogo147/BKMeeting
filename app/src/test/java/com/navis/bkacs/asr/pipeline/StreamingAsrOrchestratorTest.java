package com.navis.bkacs.asr.pipeline;

import org.junit.Assert;
import org.junit.Test;

public class StreamingAsrOrchestratorTest {
    @Test
    public void planPartialDispatch_runsInlineWhenPhase4IsDisabled() {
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
}
