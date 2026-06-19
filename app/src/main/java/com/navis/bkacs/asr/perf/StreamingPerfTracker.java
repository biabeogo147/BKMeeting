package com.navis.bkacs.asr.perf;

import java.util.ArrayList;
import java.util.List;

public class StreamingPerfTracker {
    private static volatile StreamingPerfSnapshot latestSnapshot;

    private final String runLabel;
    private long runStartedAtMs = -1L;
    private long firstPartialAtMs = -1L;
    private long finalResultAtMs = -1L;
    private long stoppedAtMs = -1L;
    private long rawFinalVisibleAtMs = -1L;
    private long punctuationStartedAtMs = -1L;
    private long punctuatedFinalVisibleAtMs = -1L;
    private long firstPartialTotalMs = -1L;
    private long firstPartialDecodeSteps = -1L;
    private int firstPartialDecoderSessionRuns = -1;
    private int firstPartialJoinerSessionRuns = -1;
    private int meaningfulPartialCount;
    private int duplicatePartialSuppressedCount;
    private long featureFramesSeen;
    private long cumulativeEncoderFrames;
    private long cumulativeValidEncoderSteps;
    private long cumulativeDecodeSteps;
    private int decoderSessionRuns;
    private int joinerSessionRuns;
    private int partialReuseHitCount;
    private int partialResumeCount;
    private int partialFullDecodeFallbackCount;
    private long resumedDecodeStepsSavedEstimate;
    private int maxQueueDepth;
    private int droppedFrameCount;
    private int partialDecodeBacklogMax;
    private int partialDecodeCoalescedCount;
    private double audioChunkCopyMsTotal;
    private double featureExtractMsTotal;
    private int featureExtractCallCount;
    private long featureMaterializeMsTotal;
    private long encoderRunMsTotal;
    private long decodeLoopMsTotal;
    private long tokenDecodeMsTotal;
    private long timestampMsTotal;
    private long postProcessMsTotal;
    private long finalTotalMs;
    private long rawFinalTotalMs = -1L;
    private long punctuationPromotionMs = -1L;
    private long sampleDurationMs = -1L;
    private int finalPromotionChangedTextCount;
    private int finalPromotionNoopCount;
    private final List<Long> partialTotalMsSamples = new ArrayList<>();
    private final List<Long> partialEventOffsetsMs = new ArrayList<>();

    public StreamingPerfTracker(String runLabel) {
        this.runLabel = runLabel == null ? "" : runLabel;
    }

    public synchronized void markRunStarted(long runStartedAtMs) {
        this.runStartedAtMs = runStartedAtMs;
    }

    public synchronized void recordMeaningfulPartial(
            long eventAtMs,
            long partialTotalMs,
            long encoderFramesThisCall,
            long validEncoderStepsThisCall,
            long decodeStepsThisCall
    ) {
        recordDecodeAttemptWork(encoderFramesThisCall, validEncoderStepsThisCall, decodeStepsThisCall, 0, 0);
        recordMeaningfulPartial(eventAtMs, partialTotalMs);
    }

    public synchronized void recordMeaningfulPartial(long eventAtMs, long partialTotalMs) {
        if (firstPartialAtMs < 0L) {
            firstPartialAtMs = eventAtMs;
        }
        meaningfulPartialCount++;
        partialTotalMsSamples.add(Math.max(0L, partialTotalMs));
        if (runStartedAtMs >= 0L && eventAtMs >= runStartedAtMs) {
            partialEventOffsetsMs.add(eventAtMs - runStartedAtMs);
        }
    }

    public synchronized void recordFirstMeaningfulPartialMetrics(
            long partialTotalMs,
            long decodeSteps,
            int decoderSessionRuns,
            int joinerSessionRuns
    ) {
        if (firstPartialTotalMs >= 0L) {
            return;
        }
        firstPartialTotalMs = Math.max(0L, partialTotalMs);
        firstPartialDecodeSteps = Math.max(0L, decodeSteps);
        firstPartialDecoderSessionRuns = Math.max(0, decoderSessionRuns);
        firstPartialJoinerSessionRuns = Math.max(0, joinerSessionRuns);
    }

    public synchronized void recordFinalResult(
            long eventAtMs,
            long finalTotalMs,
            long encoderFramesThisCall,
            long validEncoderStepsThisCall,
            long decodeStepsThisCall
    ) {
        recordDecodeAttemptWork(encoderFramesThisCall, validEncoderStepsThisCall, decodeStepsThisCall, 0, 0);
        recordFinalResult(eventAtMs, finalTotalMs);
    }

    public synchronized void recordFinalResult(long eventAtMs, long finalTotalMs) {
        finalResultAtMs = eventAtMs;
        this.finalTotalMs = Math.max(0L, finalTotalMs);
    }

    public synchronized void recordRawFinalVisible(long eventAtMs, long rawFinalTotalMs) {
        rawFinalVisibleAtMs = eventAtMs;
        this.rawFinalTotalMs = Math.max(0L, rawFinalTotalMs);
    }

    public synchronized void recordPunctuationPromotionStarted(long eventAtMs) {
        punctuationStartedAtMs = eventAtMs;
    }

    public synchronized void recordSampleDuration(long sampleDurationMs) {
        this.sampleDurationMs = Math.max(0L, sampleDurationMs);
    }

    public synchronized void recordPunctuatedFinalVisible(long eventAtMs, long punctuationPromotionMs, boolean changedText) {
        this.punctuationPromotionMs = Math.max(0L, punctuationPromotionMs);
        if (changedText) {
            if (punctuatedFinalVisibleAtMs < 0L) {
                punctuatedFinalVisibleAtMs = eventAtMs;
            }
            finalPromotionChangedTextCount++;
        } else {
            finalPromotionNoopCount++;
        }
    }

    public synchronized void recordDecodeAttemptWork(
            long encoderFramesThisCall,
            long validEncoderStepsThisCall,
            long decodeStepsThisCall,
            int decoderSessionRunsThisCall,
            int joinerSessionRunsThisCall
    ) {
        cumulativeEncoderFrames += Math.max(0L, encoderFramesThisCall);
        cumulativeValidEncoderSteps += Math.max(0L, validEncoderStepsThisCall);
        cumulativeDecodeSteps += Math.max(0L, decodeStepsThisCall);
        decoderSessionRuns += Math.max(0, decoderSessionRunsThisCall);
        joinerSessionRuns += Math.max(0, joinerSessionRunsThisCall);
    }

    public synchronized void markStopped(long stoppedAtMs) {
        this.stoppedAtMs = stoppedAtMs;
    }

    public synchronized void recordPartialReuseHit() {
        partialReuseHitCount++;
    }

    public synchronized void recordPartialResume(long savedDecodeStepsEstimate) {
        partialResumeCount++;
        resumedDecodeStepsSavedEstimate += Math.max(0L, savedDecodeStepsEstimate);
    }

    public synchronized void recordPartialFullDecodeFallback() {
        partialFullDecodeFallbackCount++;
    }

    public synchronized void recordDuplicatePartialSuppressed() {
        duplicatePartialSuppressedCount++;
    }

    public synchronized void recordFeatureFramesSeen(int frames) {
        featureFramesSeen += Math.max(0, frames);
    }

    public synchronized void recordQueueDepth(int depth) {
        maxQueueDepth = Math.max(maxQueueDepth, Math.max(0, depth));
    }

    public synchronized void recordDroppedFrame() {
        droppedFrameCount++;
    }

    public synchronized void recordPartialDecodeBacklogDepth(int depth) {
        partialDecodeBacklogMax = Math.max(partialDecodeBacklogMax, Math.max(0, depth));
    }

    public synchronized void recordPartialDecodeCoalesced() {
        partialDecodeCoalescedCount++;
    }

    public synchronized void addAudioChunkCopyMs(double durationMs) {
        audioChunkCopyMsTotal += Math.max(0.0d, durationMs);
    }

    public synchronized void recordFeatureExtract(double durationMs, int producedFrames) {
        featureExtractMsTotal += Math.max(0.0d, durationMs);
        featureExtractCallCount++;
    }

    public synchronized void addFeatureMaterializeMs(long durationMs) {
        featureMaterializeMsTotal += Math.max(0L, durationMs);
    }

    public synchronized void addEncoderRunMs(long durationMs) {
        encoderRunMsTotal += Math.max(0L, durationMs);
    }

    public synchronized void addDecodeLoopMs(long durationMs) {
        decodeLoopMsTotal += Math.max(0L, durationMs);
    }

    public synchronized void addTokenDecodeMs(long durationMs) {
        tokenDecodeMsTotal += Math.max(0L, durationMs);
    }

    public synchronized void addTimestampMs(long durationMs) {
        timestampMsTotal += Math.max(0L, durationMs);
    }

    public synchronized void addPostProcessMs(long durationMs) {
        postProcessMsTotal += Math.max(0L, durationMs);
    }

    public synchronized void incrementDecoderSessionRuns() {
        addDecoderSessionRuns(1);
    }

    public synchronized void incrementJoinerSessionRuns() {
        addJoinerSessionRuns(1);
    }

    public synchronized void addDecoderSessionRuns(int count) {
        decoderSessionRuns += Math.max(0, count);
    }

    public synchronized void addJoinerSessionRuns(int count) {
        joinerSessionRuns += Math.max(0, count);
    }

    public synchronized StreamingPerfSnapshot snapshot() {
        return new StreamingPerfSnapshot(
                runLabel,
                runStartedAtMs,
                firstPartialAtMs,
                finalResultAtMs,
                stoppedAtMs,
                rawFinalVisibleAtMs,
                punctuationStartedAtMs,
                punctuatedFinalVisibleAtMs,
                firstPartialTotalMs,
                firstPartialDecodeSteps,
                firstPartialDecoderSessionRuns,
                firstPartialJoinerSessionRuns,
                meaningfulPartialCount,
                duplicatePartialSuppressedCount,
                featureFramesSeen,
                cumulativeEncoderFrames,
                cumulativeValidEncoderSteps,
                cumulativeDecodeSteps,
                decoderSessionRuns,
                joinerSessionRuns,
                partialReuseHitCount,
                partialResumeCount,
                partialFullDecodeFallbackCount,
                resumedDecodeStepsSavedEstimate,
                maxQueueDepth,
                droppedFrameCount,
                partialDecodeBacklogMax,
                partialDecodeCoalescedCount,
                audioChunkCopyMsTotal,
                featureExtractMsTotal,
                featureExtractCallCount,
                featureMaterializeMsTotal,
                encoderRunMsTotal,
                decodeLoopMsTotal,
                tokenDecodeMsTotal,
                timestampMsTotal,
                postProcessMsTotal,
                finalTotalMs,
                rawFinalTotalMs,
                punctuationPromotionMs,
                sampleDurationMs,
                finalPromotionChangedTextCount,
                finalPromotionNoopCount,
                partialTotalMsSamples,
                partialEventOffsetsMs
        );
    }

    public synchronized StreamingPerfSnapshot publishLatest() {
        StreamingPerfSnapshot snapshot = snapshot();
        latestSnapshot = snapshot;
        return snapshot;
    }

    public static StreamingPerfSnapshot getLatestSnapshot() {
        return latestSnapshot;
    }

    public static void clearLatestSnapshot() {
        latestSnapshot = null;
    }
}
