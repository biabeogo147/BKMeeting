package com.navis.bkacs.asr.model;

import org.junit.Assert;
import org.junit.Test;

public class StreamingInferencePerfContractTest {
    @Test
    public void planPartialDecode_reusesCachedResultWhenNoNewFeaturesArrive() {
        StreamingInferenceEngine.PartialDecodePlan plan = StreamingInferenceEngine.planPartialDecode(
                true,
                64,
                64,
                true,
                true,
                120,
                16,
                false
        );

        Assert.assertEquals(
                StreamingInferenceEngine.PartialDecodeAction.REUSE_CACHED,
                plan.action
        );
        Assert.assertEquals(0, plan.resumeStep);
    }

    @Test
    public void planPartialDecode_prefersCheckpointResumeWhenNewFeaturesArrive() {
        StreamingInferenceEngine.PartialDecodePlan plan = StreamingInferenceEngine.planPartialDecode(
                true,
                96,
                64,
                true,
                true,
                80,
                16,
                false
        );

        Assert.assertEquals(
                StreamingInferenceEngine.PartialDecodeAction.RESUME_FROM_CHECKPOINT,
                plan.action
        );
        Assert.assertEquals(64, plan.resumeStep);

        int fullDecodeSteps = 120;
        int resumedDecodeSteps = Math.max(0, fullDecodeSteps - plan.resumeStep);
        Assert.assertTrue(resumedDecodeSteps < fullDecodeSteps);
    }

    @Test
    public void planPartialDecode_fallsBackToFullDecodeWithoutCheckpoint() {
        StreamingInferenceEngine.PartialDecodePlan plan = StreamingInferenceEngine.planPartialDecode(
                true,
                96,
                64,
                true,
                false,
                80,
                16,
                false
        );

        Assert.assertEquals(
                StreamingInferenceEngine.PartialDecodeAction.FULL_REDECODE,
                plan.action
        );
        Assert.assertEquals(0, plan.resumeStep);
    }

    @Test
    public void planPartialDecode_disablesResumeWhenIncrementalDecodeIsOff() {
        StreamingInferenceEngine.PartialDecodePlan plan = StreamingInferenceEngine.planPartialDecode(
                false,
                96,
                64,
                true,
                true,
                80,
                16,
                false
        );

        Assert.assertEquals(
                StreamingInferenceEngine.PartialDecodeAction.FULL_REDECODE,
                plan.action
        );
        Assert.assertEquals(0, plan.resumeStep);
    }

    @Test
    public void shouldReusePartialResult_rejectsHistoryFromPreviousSegment() {
        boolean reusable = StreamingInferenceEngine.shouldReusePartialResult(
                3,
                2,
                64,
                64,
                2_000L,
                1_900L
        );

        Assert.assertFalse(reusable);
    }

    @Test
    public void shouldReusePartialResult_acceptsSameSegmentWithSameFeatureCount() {
        boolean reusable = StreamingInferenceEngine.shouldReusePartialResult(
                4,
                4,
                72,
                72,
                2_100L,
                1_700L
        );

        Assert.assertTrue(reusable);
    }

    @Test
    public void shouldRetryEmptyPartialWithStrongerPolicy_onlyBeforeFirstMeaningfulPartial() {
        Assert.assertTrue(StreamingInferenceEngine.shouldRetryEmptyPartialWithStrongerPolicy(
                true,
                false,
                true,
                false,
                1,
                5
        ));

        Assert.assertFalse(StreamingInferenceEngine.shouldRetryEmptyPartialWithStrongerPolicy(
                false,
                false,
                true,
                false,
                1,
                5
        ));
        Assert.assertFalse(StreamingInferenceEngine.shouldRetryEmptyPartialWithStrongerPolicy(
                true,
                true,
                true,
                false,
                1,
                5
        ));
        Assert.assertFalse(StreamingInferenceEngine.shouldRetryEmptyPartialWithStrongerPolicy(
                true,
                false,
                false,
                false,
                1,
                5
        ));
        Assert.assertFalse(StreamingInferenceEngine.shouldRetryEmptyPartialWithStrongerPolicy(
                true,
                false,
                true,
                false,
                5,
                5
        ));
    }

    @Test
    public void shouldRetryEmptyPartialWithStrongerPolicy_whenInitialPassAlreadyUsesFinalBeam() {
        Assert.assertTrue(StreamingInferenceEngine.shouldRetryEmptyPartialWithStrongerPolicy(
                true,
                false,
                true,
                true,
                5,
                5
        ));
    }

    @Test
    public void planPartialDecode_forcesFullRedecodeWhenStrongerRetryRequestsSameSnapshot() {
        StreamingInferenceEngine.PartialDecodePlan plan = StreamingInferenceEngine.planPartialDecode(
                true,
                64,
                64,
                true,
                true,
                120,
                16,
                true
        );

        Assert.assertEquals(
                StreamingInferenceEngine.PartialDecodeAction.FULL_REDECODE,
                plan.action
        );
        Assert.assertEquals(0, plan.resumeStep);
    }
}
