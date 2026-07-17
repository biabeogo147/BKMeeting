package com.navis.bkacs.asr.pipeline;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.api.TokenTimestamp;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.AudioPreprocessor;
import com.navis.bkacs.asr.audio.MicrophoneCapturer;
import com.navis.bkacs.asr.audio.SampleAudioFrameExtractor;
import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.asr.model.DecodeResult;
import com.navis.bkacs.asr.model.OnnxSessionManager;
import com.navis.bkacs.asr.model.StreamingInferenceEngine;
import com.navis.bkacs.asr.perf.StreamingPerfSnapshot;
import com.navis.bkacs.asr.perf.StreamingPerfTracker;
import com.navis.bkacs.asr.vad.SegmentAssembler;
import com.navis.bkacs.asr.vad.VadDecision;
import com.navis.bkacs.asr.vad.WebRtcVadProcessor;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.runtime.PunctuationRuntime;
import com.navis.bkacs.runtime.OrtRuntimeAvailabilityChecker;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

public class StreamingAsrOrchestrator implements SpeechRecognizerEngine {
    private static final String TAG = "ASR_PIPELINE";
    private static final String PERF_TAG = "ASR_PERF";
    private static final int LIVE_MIN_PARTIAL_FEATURE_DELTA = 1;
    private static final int SAMPLE_MIN_PARTIAL_FEATURE_DELTA = 8;
    private static final int POLICY_LIVE_FIRST_PARTIAL_FEATURE_DELTA = 1;
    private static final int POLICY_SAMPLE_FIRST_PARTIAL_FEATURE_DELTA = 4;
    private static final long SAMPLE_MIN_PARTIAL_INTERVAL_MS = 1_000L;
    private static final long POLICY_LIVE_FIRST_PARTIAL_INTERVAL_MS = 120L;
    private static final long POLICY_SAMPLE_FIRST_PARTIAL_INTERVAL_MS = 400L;

    private final Context appContext;
    private final BackpressurePolicy backpressurePolicy;
    private final MonotonicClock monotonicClock;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object queueLock = new Object();
    private final Object partialDispatchLock = new Object();
    private final Object promotionStateLock = new Object();
    private final Queue<Future<?>> pendingPromotionFutures = new ArrayDeque<>();

    private RecognitionSessionConfig config = new RecognitionSessionConfig();
    private RecognitionListener listener;
    private AudioPreprocessor preprocessor;
    private MicrophoneCapturer microphone;
    private WebRtcVadProcessor vad;
    private SegmentAssembler segmentAssembler;
    private StreamingInferenceEngine inference;
    private PunctuationRuntime punctuationRuntime;
    private ModelPathResolver modelPathResolver;
    private final OnnxSessionManager sessionManager = new OnnxSessionManager();
    private final OrtRuntimeAvailabilityChecker ortRuntimeAvailabilityChecker = new OrtRuntimeAvailabilityChecker();

    private ExecutorService pipelineExecutor;
    private ExecutorService decodeExecutor;
    private ExecutorService punctuationExecutor;
    private Queue<AudioFrame> queue;
    private long lastPartialEmitAt = 0L;
    private StreamingPerfTracker perfTracker;
    private boolean partialDecodeInFlight;
    private PartialDecodeRequest pendingPartialRequest;
    private long activeRunId;
    private long latestFinalizationId;
    private boolean successfulTranscriptSeenInRun;
    private String lastSamplePartialRawText = "";
    private int lastSamplePartialProgressUnits;

    private enum PartialEmissionMode {
        LIVE_REALTIME,
        SAMPLE_THROTTLED,
        FINAL_ONLY
    }

    enum PartialDispatchAction {
        RUN_INLINE,
        SUBMIT_ASYNC,
        QUEUE_LATEST,
        REPLACE_PENDING
    }

    private static final class PartialDecodeRequest {
        final long throttleClockMs;
        final PartialEmissionMode partialEmissionMode;
        final StreamingInferenceEngine.PreparedPartialDecode preparedDecode;

        PartialDecodeRequest(
                long throttleClockMs,
                PartialEmissionMode partialEmissionMode,
                StreamingInferenceEngine.PreparedPartialDecode preparedDecode
        ) {
            this.throttleClockMs = throttleClockMs;
            this.partialEmissionMode = partialEmissionMode == null
                    ? PartialEmissionMode.LIVE_REALTIME
                    : partialEmissionMode;
            this.preparedDecode = preparedDecode;
        }
    }

    public StreamingAsrOrchestrator(Context context, BackpressurePolicy backpressurePolicy) {
        this(context, backpressurePolicy, SYSTEM_MONOTONIC_CLOCK);
    }

    StreamingAsrOrchestrator(Context context, BackpressurePolicy backpressurePolicy, MonotonicClock monotonicClock) {
        this.appContext = context.getApplicationContext();
        this.backpressurePolicy = backpressurePolicy;
        this.monotonicClock = monotonicClock == null ? SYSTEM_MONOTONIC_CLOCK : monotonicClock;
    }

    interface MonotonicClock {
        long nowMs();

        void sleepMs(long durationMs);
    }

    private static final MonotonicClock SYSTEM_MONOTONIC_CLOCK = new MonotonicClock() {
        @Override
        public long nowMs() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public void sleepMs(long durationMs) {
            SystemClock.sleep(Math.max(0L, durationMs));
        }
    };

    static PartialDispatchAction planPartialDispatch(boolean enablePartialDecodeCoalescing, boolean decodeInFlight, boolean hasPendingRequest) {
        if (!enablePartialDecodeCoalescing) {
            return PartialDispatchAction.RUN_INLINE;
        }
        if (!decodeInFlight) {
            return PartialDispatchAction.SUBMIT_ASYNC;
        }
        return hasPendingRequest ? PartialDispatchAction.REPLACE_PENDING : PartialDispatchAction.QUEUE_LATEST;
    }

    static long computeSamplePlaybackDelayMs(long playbackStartMs, long sampleOffsetMs, long nowMs) {
        long targetAtMs = playbackStartMs + Math.max(0L, sampleOffsetMs);
        return Math.max(0L, targetAtMs - nowMs);
    }

    static long awaitScheduledSampleTimeMs(MonotonicClock clock, long playbackStartMs, long sampleOffsetMs) {
        long scheduledTimeMs = playbackStartMs + Math.max(0L, sampleOffsetMs);
        waitUntilSampleTimeMs(clock, scheduledTimeMs);
        return scheduledTimeMs;
    }

    static void awaitSampleCompletionMs(MonotonicClock clock, long playbackStartMs, long sampleDurationMs) {
        waitUntilSampleTimeMs(clock, playbackStartMs + Math.max(0L, sampleDurationMs));
    }

    static boolean shouldSurfaceDecodeFailureToUi(boolean terminalSegment, boolean successfulTranscriptSeenInRun) {
        return terminalSegment && !successfulTranscriptSeenInRun;
    }

    static boolean shouldRetryStagnantSamplePartial(
            boolean sampleThrottled,
            String lastSamplePartialText,
            int lastSamplePartialProgressUnits,
            String candidateText,
            int candidateProgressUnits
    ) {
        if (!sampleThrottled) {
            return false;
        }
        String previous = normalizeTextForComparison(lastSamplePartialText);
        String candidate = normalizeTextForComparison(candidateText);
        if (previous.isEmpty() || candidate.isEmpty()) {
            return false;
        }
        if (candidate.equals(previous)) {
            return true;
        }
        return Math.max(0, candidateProgressUnits) <= Math.max(0, lastSamplePartialProgressUnits);
    }

    static boolean shouldSuppressDuplicateSamplePartial(
            boolean sampleThrottled,
            String lastSamplePartialText,
            String candidateText
    ) {
        return sampleThrottled
                && !normalizeTextForComparison(lastSamplePartialText).isEmpty()
                && normalizeTextForComparison(lastSamplePartialText)
                .equals(normalizeTextForComparison(candidateText));
    }

    private static void waitUntilSampleTimeMs(MonotonicClock clock, long scheduledTimeMs) {
        MonotonicClock activeClock = clock == null ? SYSTEM_MONOTONIC_CLOCK : clock;
        long delayMs = Math.max(0L, scheduledTimeMs - activeClock.nowMs());
        if (delayMs > 0L) {
            activeClock.sleepMs(delayMs);
        }
    }

    @Override
    public void initialize(RecognitionSessionConfig config) {
        this.config = config;
        this.preprocessor = new AudioPreprocessor(config.asr.preprocess);
        this.microphone = new MicrophoneCapturer(config.asr.audio, this::enqueueFrame);
        this.vad = new WebRtcVadProcessor(config.asr.vad);
        this.segmentAssembler = new SegmentAssembler();
        this.modelPathResolver = new ModelPathResolver(appContext, config.asr.model);
        this.queue = new ArrayDeque<>(config.asr.inference.maxBufferedChunks);

        OrtRuntimeAvailabilityChecker.Availability ortAvailability = ortRuntimeAvailabilityChecker.check();
        Log.i(TAG, "ORT_RUNTIME available=" + ortAvailability.available + " reason=" + ortAvailability.reason);
        if (!ortAvailability.available) {
            this.punctuationRuntime = null;
            emit(new RecognitionEvent.Error("ORT_RUNTIME_UNAVAILABLE", ortAvailability.reason, null));
            try {
                this.inference = new StreamingInferenceEngine(config.asr.inference, config.asr.model, null, false, sessionManager);
            } catch (Exception e) {
                this.inference = null;
                Log.e(TAG, "Failed to create inference engine after ORT availability failure", e);
            }
            startPipelineWorker();
            emit(new RecognitionEvent.StateChanged(RecognizerState.INITIALIZED));
            return;
        }

        this.punctuationRuntime = new PunctuationRuntime(appContext, config.postProcess);

        try {
            ModelPathResolver.ResolvedModelPaths paths = modelPathResolver.resolveModelPaths();
            sessionManager.load(paths, config.asr.inference, config.asr.model, config.asr.runtime);
            Log.i(TAG, "ONNX loaded from: " + config.asr.model.modelName);
            Log.i(TAG, "ASR_RUNTIME " + sessionManager.getDiagnostics().toLogLine());
            this.inference = new StreamingInferenceEngine(config.asr.inference, config.asr.model, paths, sessionManager.isLoaded(), sessionManager);
        } catch (Exception e) {
            emit(new RecognitionEvent.Error("MODEL_LOAD_FAILED", e.getMessage(), e));
            Log.w(TAG, "Model load failed", e);
            try {
                this.inference = new StreamingInferenceEngine(config.asr.inference, config.asr.model, null, false, sessionManager);
            } catch (Exception e2) {
                this.inference = null;
                Log.e(TAG, "Failed to create inference engine", e2);
            }
        }

        startPipelineWorker();
        emit(new RecognitionEvent.StateChanged(RecognizerState.INITIALIZED));
    }

    @Override
    public void reconfigure(RecognitionSessionConfig config) {
        stop();
        releasePipelineOnly();
        initialize(config);
    }

    @Override
    public void start() {
        if (running.get()) {
            return;
        }
        running.set(true);
        beginPerfRun("live");
        microphone.start(sessionId -> preprocessor.attach(sessionId));
        emit(new RecognitionEvent.StateChanged(RecognizerState.RUNNING));
    }

    @Override
    public void stop() {
        if (!running.get()) {
            return;
        }
        running.set(false);
        microphone.stop();
        waitForFinalPromotion(flushFinalSegment(true));
        emit(new RecognitionEvent.StateChanged(RecognizerState.STOPPED));
        finishPerfRun();
    }

    @Override
    public void release() {
        stop();
        releasePipelineOnly();
        emit(new RecognitionEvent.StateChanged(RecognizerState.RELEASED));
    }

    @Override
    public void setListener(RecognitionListener listener) {
        this.listener = listener;
    }

    private void runExternalFrames(Iterable<AudioFrame> frames, PartialEmissionMode partialEmissionMode) {
        if (frames == null || preprocessor == null || vad == null || inference == null) {
            return;
        }
        beginPerfRun(partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED ? "sample" : "external");
        emit(new RecognitionEvent.StateChanged(RecognizerState.RUNNING));
        for (AudioFrame frame : frames) {
            if (frame != null) {
                processFrame(frame, partialEmissionMode);
            }
        }
        waitForFinalPromotion(flushFinalSegment(true));
        emit(new RecognitionEvent.StateChanged(RecognizerState.STOPPED));
        finishPerfRun();
    }

    @Override
    public void updatePostProcessModel(PostProcessConfig.ModelConfig modelConfig) {
        if (punctuationRuntime != null) {
            punctuationRuntime.updateModel(modelConfig);
        }
    }

    @Override
    public void runSample(String assetPath) {
        if (inference == null) {
            emit(new RecognitionEvent.Error("ENGINE_NOT_READY", "Engine is unavailable", null));
            return;
        }
        try {
            SampleAudioFrameExtractor.SampleSequence sequence = SampleAudioFrameExtractor.extractSequenceFromAsset(
                    appContext,
                    assetPath,
                    config.asr.audio.sampleRate,
                    config.asr.audio.chunkMs
            );
            runPacedSample(sequence);
        } catch (Exception e) {
            emit(new RecognitionEvent.Error("SAMPLE_DECODE_FAILED", e.getMessage(), e));
        }
    }

    private void runPacedSample(SampleAudioFrameExtractor.SampleSequence sequence) {
        if (sequence == null || preprocessor == null || vad == null || inference == null) {
            return;
        }
        beginPerfRun("sample");
        if (perfTracker != null) {
            perfTracker.recordSampleDuration(sequence.durationMs);
        }
        emit(new RecognitionEvent.StateChanged(RecognizerState.RUNNING));
        long playbackStartMs = monotonicClock.nowMs();
        for (SampleAudioFrameExtractor.SampleChunk chunk : sequence.chunks) {
            long captureTimeMs = awaitScheduledSampleTimeMs(
                    monotonicClock,
                    playbackStartMs,
                    chunk.sampleOffsetMs
            );
            processFrame(
                    new AudioFrame(chunk.samples, sequence.sampleRate, sequence.channels, captureTimeMs),
                    PartialEmissionMode.SAMPLE_THROTTLED
            );
        }
        awaitSampleCompletionMs(monotonicClock, playbackStartMs, sequence.durationMs);
        waitForFinalPromotion(flushFinalSegment(true));
        emit(new RecognitionEvent.StateChanged(RecognizerState.STOPPED));
        finishPerfRun();
    }

    private void startPipelineWorker() {
        if (pipelineExecutor != null) {
            pipelineExecutor.shutdownNow();
        }
        if (decodeExecutor != null) {
            decodeExecutor.shutdownNow();
        }
        pipelineExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "asr-pipeline-worker");
            t.setPriority(Thread.NORM_PRIORITY);
            return t;
        });
        decodeExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "asr-decode-worker");
            t.setPriority(Thread.NORM_PRIORITY);
            return t;
        });
        punctuationExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "asr-punctuation-worker");
            t.setPriority(Thread.NORM_PRIORITY);
            return t;
        });

        pipelineExecutor.execute(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                AudioFrame frame = pollFrameBlocking();
                if (frame == null) {
                    continue;
                }
                processFrame(frame, PartialEmissionMode.LIVE_REALTIME);
            }
        });
    }

    private void processFrame(AudioFrame frame) {
        processFrame(frame, PartialEmissionMode.LIVE_REALTIME);
    }

    private void processFrame(AudioFrame frame, PartialEmissionMode partialEmissionMode) {
        AudioFrame processed = preprocessor.process(frame);

        if (!config.asr.pipeline.enableVad) {
            segmentAssembler.append(processed);
            inference.acceptAudioChunk(processed);
            if (partialEmissionMode != PartialEmissionMode.FINAL_ONLY) {
                maybeEmitPartial(processed.captureTimeMs, partialEmissionMode);
            }
            return;
        }

        VadDecision decision = vad.process(processed);
        if (decision == VadDecision.SPEECH) {
            segmentAssembler.append(processed);
            inference.acceptAudioChunk(processed);
            if (partialEmissionMode != PartialEmissionMode.FINAL_ONLY) {
                maybeEmitPartial(processed.captureTimeMs, partialEmissionMode);
            }
        } else if (decision == VadDecision.END_OF_SEGMENT) {
            flushFinalSegment(false);
        }
    }

    private void enqueueFrame(AudioFrame frame) {
        synchronized (queueLock) {
            if (queue == null) {
                return;
            }
            if (queue.size() >= config.asr.inference.maxBufferedChunks) {
                if (perfTracker != null) {
                    perfTracker.recordDroppedFrame();
                }
                if (backpressurePolicy == BackpressurePolicy.DROP_OLDEST) {
                    queue.poll();
                } else {
                    return;
                }
            }
            queue.offer(frame);
            if (perfTracker != null) {
                perfTracker.recordQueueDepth(queue.size());
            }
            queueLock.notifyAll();
        }
    }

    private AudioFrame pollFrameBlocking() {
        synchronized (queueLock) {
            while ((queue == null || queue.isEmpty()) && (pipelineExecutor != null && !pipelineExecutor.isShutdown())) {
                try {
                    queueLock.wait(100L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
            return queue == null ? null : queue.poll();
        }
    }

    private void maybeEmitPartial(long audioTimeMs, PartialEmissionMode partialEmissionMode) {
        if (inference == null) {
            return;
        }

        long throttleClockMs = audioTimeMs;
        boolean firstPartialPending = lastPartialEmitAt <= 0L;
        long minIntervalMs = partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED
                ? Math.max(SAMPLE_MIN_PARTIAL_INTERVAL_MS, config.asr.inference.emitPartialIntervalMs * 4L)
                : config.asr.inference.emitPartialIntervalMs;
        int minNewFeatureFrames = partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED
                ? SAMPLE_MIN_PARTIAL_FEATURE_DELTA
                : LIVE_MIN_PARTIAL_FEATURE_DELTA;
        if (config.asr.inference.enablePartialDecodePolicy && firstPartialPending) {
            minIntervalMs = partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED
                    ? POLICY_SAMPLE_FIRST_PARTIAL_INTERVAL_MS
                    : Math.min(config.asr.inference.emitPartialIntervalMs, POLICY_LIVE_FIRST_PARTIAL_INTERVAL_MS);
            minNewFeatureFrames = partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED
                    ? POLICY_SAMPLE_FIRST_PARTIAL_FEATURE_DELTA
                    : POLICY_LIVE_FIRST_PARTIAL_FEATURE_DELTA;
        }

        if (throttleClockMs - lastPartialEmitAt < minIntervalMs) {
            return;
        }

        StreamingInferenceEngine.PreparedPartialDecode preparedDecode =
                inference.preparePartialDecodeSnapshot(minNewFeatureFrames);
        if (preparedDecode == null) {
            return;
        }

        PartialDecodeRequest request = new PartialDecodeRequest(
                throttleClockMs,
                partialEmissionMode,
                preparedDecode
        );
        lastPartialEmitAt = throttleClockMs;
        if (!config.asr.inference.enablePartialDecodeCoalescing) {
            executePartialDecodeRequest(request);
            return;
        }
        dispatchPartialDecodeRequest(request);
    }

    private void dispatchPartialDecodeRequest(PartialDecodeRequest request) {
        boolean submitAsync = false;
        synchronized (partialDispatchLock) {
            PartialDispatchAction action = planPartialDispatch(
                    config != null && config.asr != null && config.asr.inference.enablePartialDecodeCoalescing,
                    partialDecodeInFlight,
                    pendingPartialRequest != null
            );
            switch (action) {
                case RUN_INLINE:
                    break;
                case SUBMIT_ASYNC:
                    partialDecodeInFlight = true;
                    submitAsync = true;
                    recordPartialBacklogDepthLocked();
                    break;
                case QUEUE_LATEST:
                    pendingPartialRequest = request;
                    recordPartialBacklogDepthLocked();
                    return;
                case REPLACE_PENDING:
                    pendingPartialRequest = request;
                    if (perfTracker != null) {
                        perfTracker.recordPartialDecodeCoalesced();
                    }
                    recordPartialBacklogDepthLocked();
                    return;
            }
        }

        if (!submitAsync) {
            executePartialDecodeRequest(request);
            return;
        }

        try {
            decodeExecutor.execute(() -> drainPartialDecodeRequests(request));
        } catch (RejectedExecutionException ignored) {
            synchronized (partialDispatchLock) {
                partialDecodeInFlight = false;
                pendingPartialRequest = null;
                recordPartialBacklogDepthLocked();
            }
            executePartialDecodeRequest(request);
        }
    }

    private void drainPartialDecodeRequests(PartialDecodeRequest initialRequest) {
        PartialDecodeRequest current = initialRequest;
        while (current != null && !Thread.currentThread().isInterrupted()) {
            executePartialDecodeRequest(current);
            synchronized (partialDispatchLock) {
                current = pendingPartialRequest;
                pendingPartialRequest = null;
                if (current == null) {
                    partialDecodeInFlight = false;
                }
                recordPartialBacklogDepthLocked();
            }
        }
    }

    private void executePartialDecodeRequest(PartialDecodeRequest request) {
        if (request == null || inference == null) {
            return;
        }
        long partialStartedAtMs = SystemClock.elapsedRealtime();
        DecodedTokensResult partialTokens = request.preparedDecode == null
                ? inference.decodePartial()
                : inference.decodePreparedPartial(request.preparedDecode);
        if (partialTokens == null) {
            return;
        }
        if (partialTokens.hasFailure()) {
            logDecodeFailure("partial", partialTokens, false);
            return;
        }
        if (shouldRetryStagnantSamplePartial(
                request.partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED,
                lastSamplePartialRawText,
                lastSamplePartialProgressUnits,
                partialTokens.rawText,
                computePartialProgressUnits(partialTokens.rawText, partialTokens.tokens)
        ) && request.preparedDecode != null) {
            DecodedTokensResult strongerPartialTokens = inference.decodePreparedPartialWithStrongerPolicy(
                    request.preparedDecode
            );
            if (strongerPartialTokens != null) {
                if (strongerPartialTokens.hasFailure()) {
                    logDecodeFailure("partial-strong-retry", strongerPartialTokens, false);
                } else {
                    partialTokens = strongerPartialTokens;
                }
            }
        }
        DecodeResult partial = postProcessDecode(partialTokens, shouldPostProcessPartial());
        long partialTotalMs = SystemClock.elapsedRealtime() - partialStartedAtMs;
        String partialText = partial.text == null ? "" : partial.text.trim();
        if (!partialText.isEmpty()) {
            if (shouldSuppressDuplicateSamplePartial(
                    request.partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED,
                    lastSamplePartialRawText,
                    partialTokens.rawText
            )) {
                if (perfTracker != null) {
                    perfTracker.recordDuplicatePartialSuppressed();
                }
                return;
            }
            rememberSamplePartial(partialTokens);
            noteSuccessfulTranscript();
            emit(new RecognitionEvent.PartialResult(partial.text, partial.tokens));
            if (perfTracker != null) {
                StreamingInferenceEngine.DecodeCallMetrics metrics = inference.getLastDecodeCallMetrics();
                perfTracker.recordFirstMeaningfulPartialMetrics(
                        partialTotalMs,
                        metrics.decodeStepsThisCall,
                        metrics.decoderSessionRunsThisCall,
                        metrics.joinerSessionRunsThisCall
                );
                perfTracker.recordMeaningfulPartial(SystemClock.elapsedRealtime(), partialTotalMs);
            }
        }
    }

    private Future<?> flushFinalSegment(boolean terminalSegment) {
        clearPendingPartialDecodeRequests();
        waitForPartialDecodeIdle();
        if (segmentAssembler == null || segmentAssembler.isEmpty()) {
            if (inference != null) {
                inference.resetSegment();
            }
            resetSamplePartialState();
            return null;
        }
        long finalStartedAtMs = SystemClock.elapsedRealtime();
        DecodedTokensResult decodedTokens = inference.finalizeSegment();
        if (!isAsynchronousFinalPunctuationEnabled()) {
            DecodeResult result = postProcessDecode(decodedTokens, true);
            long finalTotalMs = SystemClock.elapsedRealtime() - finalStartedAtMs;
            if (perfTracker != null) {
                perfTracker.recordFinalResult(SystemClock.elapsedRealtime(), finalTotalMs);
            }
            noteSuccessfulTranscript();
            emit(new RecognitionEvent.FinalResult(result.text, result.tokens));
            segmentAssembler.clear();
            resetSamplePartialState();
            return null;
        }

        if (decodedTokens == null) {
            segmentAssembler.clear();
            resetSamplePartialState();
            return null;
        }

        if (decodedTokens.hasFailure()) {
            logDecodeFailure("final", decodedTokens, terminalSegment);
            if (shouldSurfaceDecodeFailureToUi(terminalSegment, successfulTranscriptSeenInRun)) {
                emit(new RecognitionEvent.Error(
                        decodedTokens.failureCode,
                        decodedTokens.failureMessage,
                        null
                ));
            }
            segmentAssembler.clear();
            resetSamplePartialState();
            return null;
        }

        long rawFinalVisibleAtMs = SystemClock.elapsedRealtime();
        long rawFinalTotalMs = rawFinalVisibleAtMs - finalStartedAtMs;
        if (perfTracker != null) {
            perfTracker.recordRawFinalVisible(rawFinalVisibleAtMs, rawFinalTotalMs);
        }
        noteSuccessfulTranscript();
        emit(new RecognitionEvent.RawFinalResult(decodedTokens.rawText, decodedTokens.tokens));

        long runId = snapshotActiveRunId();
        long finalizationId = nextFinalizationId();
        segmentAssembler.clear();
        resetSamplePartialState();

        return runFinalPunctuationPromotionAsync(
                decodedTokens,
                finalStartedAtMs,
                rawFinalVisibleAtMs,
                terminalSegment,
                runId,
                finalizationId
        );
    }

    private DecodeResult postProcessDecode(DecodedTokensResult decodedTokens, boolean shouldPostProcess) {
        if (decodedTokens == null) {
            return new DecodeResult("", null);
        }
        long postProcessStartedAtMs = SystemClock.elapsedRealtime();
        String text = !shouldPostProcess || punctuationRuntime == null
                ? decodedTokens.rawText
                : punctuationRuntime.process(decodedTokens);
        if (perfTracker != null) {
            perfTracker.addPostProcessMs(SystemClock.elapsedRealtime() - postProcessStartedAtMs);
        }
        return new DecodeResult(text, decodedTokens.tokens);
    }

    private boolean shouldPostProcessPartial() {
        PostProcessConfig postProcessConfig = config == null ? null : config.postProcess;
        PostProcessConfig.ModelConfig modelConfig = postProcessConfig == null ? null : postProcessConfig.model;
        return postProcessConfig != null
                && postProcessConfig.enabled
                && modelConfig != null
                && modelConfig.isRealtime;
    }

    private boolean isAsynchronousFinalPunctuationEnabled() {
        return config != null
                && config.asr != null
                && config.asr.inference.enableAsynchronousFinalPunctuation;
    }

    private Future<?> runFinalPunctuationPromotionAsync(
            DecodedTokensResult decodedTokens,
            long finalStartedAtMs,
            long rawFinalVisibleAtMs,
            boolean terminalSegment,
            long runId,
            long finalizationId
    ) {
        Future<?> task;
        try {
            task = punctuationExecutor.submit(() -> {
            long promotionStartedAtMs = SystemClock.elapsedRealtime();
            if (perfTracker != null) {
                perfTracker.recordPunctuationPromotionStarted(promotionStartedAtMs);
            }

            String promotedText;
            boolean shouldApplyPunctuation = config != null
                    && config.postProcess != null
                    && config.postProcess.enabled
                    && punctuationRuntime != null;
            if (shouldApplyPunctuation) {
                PostProcessConfig.StrategyConfig strategyConfig =
                        config.postProcess.strategy == null
                                ? PostProcessConfig.StrategyConfig.defaultsForWindow(config.postProcess.windowTokenCount)
                                : config.postProcess.strategy;
                if (strategyConfig.mode == PostProcessConfig.StrategyConfig.Mode.FAST_PROMOTE_THEN_REFINE) {
                    long fastStartedAtMs = SystemClock.elapsedRealtime();
                    try {
                        promotedText = punctuationRuntime.processFastPromoteCandidate(decodedTokens);
                    } finally {
                        if (perfTracker != null) {
                            perfTracker.addPostProcessMs(SystemClock.elapsedRealtime() - fastStartedAtMs);
                        }
                    }

                    long fastCompletedAtMs = SystemClock.elapsedRealtime();
                    boolean fastChangedText = isMeaningfullyDifferent(decodedTokens.rawText, promotedText);
                    if (perfTracker != null) {
                        perfTracker.recordPunctuatedFinalVisible(
                                fastCompletedAtMs,
                                fastCompletedAtMs - promotionStartedAtMs,
                                fastChangedText
                        );
                    }
                    if (fastChangedText && isCurrentFinalization(runId, finalizationId)) {
                        emit(new RecognitionEvent.FinalResult(promotedText, decodedTokens.tokens));
                    }

                    if (punctuationRuntime.requiresFastPromoteRefinement(decodedTokens)) {
                        long refineStartedAtMs = SystemClock.elapsedRealtime();
                        String refinedText;
                        try {
                            refinedText = punctuationRuntime.processFullTranscript(decodedTokens);
                        } finally {
                            if (perfTracker != null) {
                                perfTracker.addPostProcessMs(SystemClock.elapsedRealtime() - refineStartedAtMs);
                            }
                        }
                        long promotionCompletedAtMs = SystemClock.elapsedRealtime();
                        if (perfTracker != null) {
                            perfTracker.recordFinalResult(
                                    promotionCompletedAtMs,
                                    promotionCompletedAtMs - finalStartedAtMs
                            );
                        }
                        if (isMeaningfullyDifferent(promotedText, refinedText)
                                && isCurrentFinalization(runId, finalizationId)) {
                            emit(new RecognitionEvent.FinalResult(refinedText, decodedTokens.tokens));
                        }
                    } else {
                        long promotionCompletedAtMs = fastCompletedAtMs;
                        if (perfTracker != null) {
                            perfTracker.recordFinalResult(
                                    promotionCompletedAtMs,
                                    promotionCompletedAtMs - finalStartedAtMs
                            );
                        }
                    }
                    return null;
                } else {
                    long postProcessStartedAtMs = SystemClock.elapsedRealtime();
                    try {
                        promotedText = punctuationRuntime.process(decodedTokens);
                    } finally {
                        if (perfTracker != null) {
                            perfTracker.addPostProcessMs(SystemClock.elapsedRealtime() - postProcessStartedAtMs);
                        }
                    }
                }
            } else {
                promotedText = decodedTokens.rawText;
            }

            long promotionCompletedAtMs = SystemClock.elapsedRealtime();
            long promotionDurationMs = promotionCompletedAtMs - promotionStartedAtMs;
            boolean changedText = isMeaningfullyDifferent(decodedTokens.rawText, promotedText);

            if (perfTracker != null) {
                perfTracker.recordPunctuatedFinalVisible(promotionCompletedAtMs, promotionDurationMs, changedText);
                perfTracker.recordFinalResult(promotionCompletedAtMs, promotionCompletedAtMs - finalStartedAtMs);
            }

            if (changedText && isCurrentFinalization(runId, finalizationId)) {
                emit(new RecognitionEvent.FinalResult(promotedText, decodedTokens.tokens));
            }
            return null;
            });
        } catch (RejectedExecutionException rejectedExecutionException) {
            emit(new RecognitionEvent.Error(
                    "FINAL_PROMOTION_FAILED",
                    rejectedExecutionException.getMessage(),
                    rejectedExecutionException
            ));
            return null;
        }
        synchronized (promotionStateLock) {
            pendingPromotionFutures.offer(task);
        }
        return task;
    }

    private static boolean isMeaningfullyDifferent(String rawText, String promotedText) {
        return !normalizeTextForComparison(rawText).equals(normalizeTextForComparison(promotedText));
    }

    private static String normalizeTextForComparison(String text) {
        return text == null ? "" : text.trim();
    }

    private static int computePartialProgressUnits(String partialText, List<TokenTimestamp> tokens) {
        if (tokens != null && !tokens.isEmpty()) {
            return tokens.size();
        }
        String normalized = normalizeTextForComparison(partialText);
        if (normalized.isEmpty()) {
            return 0;
        }
        return normalized.split("\\s+").length;
    }

    private long snapshotActiveRunId() {
        synchronized (promotionStateLock) {
            return activeRunId;
        }
    }

    private long nextFinalizationId() {
        synchronized (promotionStateLock) {
            latestFinalizationId++;
            return latestFinalizationId;
        }
    }

    private boolean isCurrentFinalization(long runId, long finalizationId) {
        synchronized (promotionStateLock) {
            return activeRunId == runId && latestFinalizationId == finalizationId;
        }
    }

    private List<Future<?>> drainPendingPromotionFutures(Future<?> promotionFuture) {
        List<Future<?>> futuresToWait = new ArrayList<>();
        synchronized (promotionStateLock) {
            while (!pendingPromotionFutures.isEmpty()) {
                futuresToWait.add(pendingPromotionFutures.poll());
            }
        }
        if (promotionFuture != null && !futuresToWait.contains(promotionFuture)) {
            futuresToWait.add(promotionFuture);
        }
        return futuresToWait;
    }

    private void waitForFinalPromotion(Future<?> promotionFuture) {
        for (Future<?> future : drainPendingPromotionFutures(promotionFuture)) {
            if (future == null) {
                continue;
            }
            try {
                future.get();
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                return;
            } catch (ExecutionException executionException) {
                Throwable cause = executionException.getCause();
                emit(new RecognitionEvent.Error(
                        "FINAL_PROMOTION_FAILED",
                        cause == null ? executionException.getMessage() : cause.getMessage(),
                        cause == null ? executionException : cause
                ));
            }
        }
    }

    private void releasePipelineOnly() {
        if (pipelineExecutor != null) {
            pipelineExecutor.shutdownNow();
            pipelineExecutor = null;
        }
        if (decodeExecutor != null) {
            decodeExecutor.shutdownNow();
            decodeExecutor = null;
        }
        if (punctuationExecutor != null) {
            punctuationExecutor.shutdownNow();
            punctuationExecutor = null;
        }
        if (vad != null) {
            vad.close();
            vad = null;
        }
        if (preprocessor != null) {
            preprocessor.release();
            preprocessor = null;
        }
        microphone = null;
        segmentAssembler = null;
        inference = null;
        modelPathResolver = null;
        queue = null;
        lastPartialEmitAt = 0L;
        perfTracker = null;
        resetSamplePartialState();
        synchronized (partialDispatchLock) {
            partialDecodeInFlight = false;
            pendingPartialRequest = null;
        }
        synchronized (promotionStateLock) {
            latestFinalizationId = 0L;
            pendingPromotionFutures.clear();
        }
        if (punctuationRuntime != null) {
            punctuationRuntime.release();
            punctuationRuntime = null;
        }
        sessionManager.close();
    }

    private void emit(RecognitionEvent event) {
        RecognitionListener l = listener;
        if (l != null) {
            l.onEvent(event);
        }
    }

    private void noteSuccessfulTranscript() {
        successfulTranscriptSeenInRun = true;
    }

    private void rememberSamplePartial(DecodedTokensResult partialTokens) {
        if (partialTokens == null) {
            return;
        }
        lastSamplePartialRawText = normalizeTextForComparison(partialTokens.rawText);
        lastSamplePartialProgressUnits = computePartialProgressUnits(
                partialTokens.rawText,
                partialTokens.tokens
        );
    }

    private void resetSamplePartialState() {
        lastSamplePartialRawText = "";
        lastSamplePartialProgressUnits = 0;
    }

    private void logDecodeFailure(String stage, DecodedTokensResult decodedTokens, boolean terminalSegment) {
        if (decodedTokens == null || !decodedTokens.hasFailure()) {
            return;
        }
        Log.w(
                TAG,
                "DECODE_FAILURE stage=" + stage
                        + " terminal=" + terminalSegment
                        + " code=" + decodedTokens.failureCode
                        + " message=" + decodedTokens.failureMessage
        );
    }

    private void beginPerfRun(String runLabel) {
        StreamingPerfTracker.clearLatestSnapshot();
        perfTracker = new StreamingPerfTracker(runLabel);
        perfTracker.markRunStarted(SystemClock.elapsedRealtime());
        successfulTranscriptSeenInRun = false;
        resetSamplePartialState();
        synchronized (promotionStateLock) {
            activeRunId++;
            latestFinalizationId = 0L;
        }
        if (inference != null) {
            inference.setPerfTracker(perfTracker);
        }
    }

    private void finishPerfRun() {
        if (perfTracker == null) {
            return;
        }
        perfTracker.markStopped(SystemClock.elapsedRealtime());
        StreamingPerfSnapshot snapshot = perfTracker.publishLatest();
        Log.i(PERF_TAG, snapshot.toJson());
    }

    private void waitForPartialDecodeIdle() {
        while (true) {
            synchronized (partialDispatchLock) {
                if (!partialDecodeInFlight) {
                    recordPartialBacklogDepthLocked();
                    return;
                }
            }
            SystemClock.sleep(10L);
        }
    }

    private void clearPendingPartialDecodeRequests() {
        synchronized (partialDispatchLock) {
            pendingPartialRequest = null;
            recordPartialBacklogDepthLocked();
        }
    }

    private void recordPartialBacklogDepthLocked() {
        if (perfTracker != null) {
            perfTracker.recordPartialDecodeBacklogDepth(pendingPartialRequest == null ? 0 : 1);
        }
    }
}
