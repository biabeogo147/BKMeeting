package com.navis.bkacs.asr.perf;

import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class StreamingPerfSnapshot {
    private static final Gson GSON = new Gson();

    public final String runLabel;
    public final long runStartedAtMs;
    public final long firstPartialAtMs;
    public final long finalResultAtMs;
    public final long stoppedAtMs;
    public final long rawFinalVisibleAtMs;
    public final long punctuationStartedAtMs;
    public final long punctuatedFinalVisibleAtMs;
    public final long rawFinalVisibleMs;
    public final long punctuationStartedMs;
    public final long punctuatedFinalVisibleMs;
    public final long firstPartialTotalMs;
    public final long firstPartialDecodeSteps;
    public final int firstPartialDecoderSessionRuns;
    public final int firstPartialJoinerSessionRuns;
    public final int meaningfulPartialCount;
    public final int duplicatePartialSuppressedCount;
    public final long featureFramesSeen;
    public final long cumulativeEncoderFrames;
    public final long cumulativeValidEncoderSteps;
    public final long cumulativeDecodeSteps;
    public final int decoderSessionRuns;
    public final int joinerSessionRuns;
    public final int partialReuseHitCount;
    public final int partialResumeCount;
    public final int partialFullDecodeFallbackCount;
    public final long resumedDecodeStepsSavedEstimate;
    public final int maxQueueDepth;
    public final int droppedFrameCount;
    public final int partialDecodeBacklogMax;
    public final int partialDecodeCoalescedCount;
    public final double audioChunkCopyMsTotal;
    public final double featureExtractMsTotal;
    public final int featureExtractCallCount;
    public final long featureMaterializeMsTotal;
    public final long encoderRunMsTotal;
    public final long decodeLoopMsTotal;
    public final long tokenDecodeMsTotal;
    public final long timestampMsTotal;
    public final long postProcessMsTotal;
    public final long finalTotalMs;
    public final long rawFinalTotalMs;
    public final long punctuationPromotionMs;
    public final long sampleDurationMs;
    public final long rawFinalLagAfterAudioMs;
    public final long punctuatedFinalLagAfterAudioMs;
    public final int finalPromotionChangedTextCount;
    public final int finalPromotionNoopCount;
    public final List<Long> partialTotalMsSamples;
    public final List<Long> partialEventOffsetsMs;

    public StreamingPerfSnapshot(
            String runLabel,
            long runStartedAtMs,
            long firstPartialAtMs,
            long finalResultAtMs,
            long stoppedAtMs,
            long rawFinalVisibleAtMs,
            long punctuationStartedAtMs,
            long punctuatedFinalVisibleAtMs,
            long firstPartialTotalMs,
            long firstPartialDecodeSteps,
            int firstPartialDecoderSessionRuns,
            int firstPartialJoinerSessionRuns,
            int meaningfulPartialCount,
            int duplicatePartialSuppressedCount,
            long featureFramesSeen,
            long cumulativeEncoderFrames,
            long cumulativeValidEncoderSteps,
            long cumulativeDecodeSteps,
            int decoderSessionRuns,
            int joinerSessionRuns,
            int partialReuseHitCount,
            int partialResumeCount,
            int partialFullDecodeFallbackCount,
            long resumedDecodeStepsSavedEstimate,
            int maxQueueDepth,
            int droppedFrameCount,
            int partialDecodeBacklogMax,
            int partialDecodeCoalescedCount,
            double audioChunkCopyMsTotal,
            double featureExtractMsTotal,
            int featureExtractCallCount,
            long featureMaterializeMsTotal,
            long encoderRunMsTotal,
            long decodeLoopMsTotal,
            long tokenDecodeMsTotal,
            long timestampMsTotal,
            long postProcessMsTotal,
            long finalTotalMs,
            long rawFinalTotalMs,
            long punctuationPromotionMs,
            long sampleDurationMs,
            int finalPromotionChangedTextCount,
            int finalPromotionNoopCount,
            List<Long> partialTotalMsSamples,
            List<Long> partialEventOffsetsMs
    ) {
        this.runLabel = runLabel == null ? "" : runLabel;
        this.runStartedAtMs = runStartedAtMs;
        this.firstPartialAtMs = firstPartialAtMs;
        this.finalResultAtMs = finalResultAtMs;
        this.stoppedAtMs = stoppedAtMs;
        this.rawFinalVisibleAtMs = rawFinalVisibleAtMs;
        this.punctuationStartedAtMs = punctuationStartedAtMs;
        this.punctuatedFinalVisibleAtMs = punctuatedFinalVisibleAtMs;
        this.rawFinalVisibleMs = elapsedFromStart(rawFinalVisibleAtMs);
        this.punctuationStartedMs = elapsedFromStart(punctuationStartedAtMs);
        this.punctuatedFinalVisibleMs = elapsedFromStart(punctuatedFinalVisibleAtMs);
        this.firstPartialTotalMs = Math.max(-1L, firstPartialTotalMs);
        this.firstPartialDecodeSteps = Math.max(-1L, firstPartialDecodeSteps);
        this.firstPartialDecoderSessionRuns = Math.max(-1, firstPartialDecoderSessionRuns);
        this.firstPartialJoinerSessionRuns = Math.max(-1, firstPartialJoinerSessionRuns);
        this.meaningfulPartialCount = meaningfulPartialCount;
        this.duplicatePartialSuppressedCount = duplicatePartialSuppressedCount;
        this.featureFramesSeen = featureFramesSeen;
        this.cumulativeEncoderFrames = cumulativeEncoderFrames;
        this.cumulativeValidEncoderSteps = cumulativeValidEncoderSteps;
        this.cumulativeDecodeSteps = cumulativeDecodeSteps;
        this.decoderSessionRuns = decoderSessionRuns;
        this.joinerSessionRuns = joinerSessionRuns;
        this.partialReuseHitCount = partialReuseHitCount;
        this.partialResumeCount = partialResumeCount;
        this.partialFullDecodeFallbackCount = partialFullDecodeFallbackCount;
        this.resumedDecodeStepsSavedEstimate = resumedDecodeStepsSavedEstimate;
        this.maxQueueDepth = maxQueueDepth;
        this.droppedFrameCount = droppedFrameCount;
        this.partialDecodeBacklogMax = partialDecodeBacklogMax;
        this.partialDecodeCoalescedCount = partialDecodeCoalescedCount;
        this.audioChunkCopyMsTotal = Math.max(0.0d, audioChunkCopyMsTotal);
        this.featureExtractMsTotal = Math.max(0.0d, featureExtractMsTotal);
        this.featureExtractCallCount = Math.max(0, featureExtractCallCount);
        this.featureMaterializeMsTotal = featureMaterializeMsTotal;
        this.encoderRunMsTotal = encoderRunMsTotal;
        this.decodeLoopMsTotal = decodeLoopMsTotal;
        this.tokenDecodeMsTotal = tokenDecodeMsTotal;
        this.timestampMsTotal = timestampMsTotal;
        this.postProcessMsTotal = postProcessMsTotal;
        this.finalTotalMs = finalTotalMs;
        this.rawFinalTotalMs = Math.max(-1L, rawFinalTotalMs);
        this.punctuationPromotionMs = Math.max(-1L, punctuationPromotionMs);
        this.sampleDurationMs = Math.max(-1L, sampleDurationMs);
        this.rawFinalLagAfterAudioMs = lagAfterAudio(this.rawFinalVisibleMs, this.sampleDurationMs);
        this.punctuatedFinalLagAfterAudioMs = lagAfterAudio(this.punctuatedFinalVisibleMs, this.sampleDurationMs);
        this.finalPromotionChangedTextCount = Math.max(0, finalPromotionChangedTextCount);
        this.finalPromotionNoopCount = Math.max(0, finalPromotionNoopCount);
        this.partialTotalMsSamples = immutableCopy(partialTotalMsSamples);
        this.partialEventOffsetsMs = immutableCopy(partialEventOffsetsMs);
    }

    public long getTtfpMs() {
        return elapsedFromStart(firstPartialAtMs);
    }

    public long getFinalMs() {
        return elapsedFromStart(finalResultAtMs);
    }

    public long getStoppedMs() {
        return elapsedFromStart(stoppedAtMs);
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    private long elapsedFromStart(long eventAtMs) {
        if (runStartedAtMs < 0L || eventAtMs < runStartedAtMs) {
            return -1L;
        }
        return eventAtMs - runStartedAtMs;
    }

    private static long lagAfterAudio(long eventOffsetMs, long sampleDurationMs) {
        if (eventOffsetMs < 0L || sampleDurationMs < 0L) {
            return -1L;
        }
        return eventOffsetMs - sampleDurationMs;
    }

    private static List<Long> immutableCopy(List<Long> values) {
        if (values == null || values.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(values));
    }
}
