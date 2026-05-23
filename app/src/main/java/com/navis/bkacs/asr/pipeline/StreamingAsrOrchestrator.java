package com.navis.bkacs.asr.pipeline;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognitionSessionConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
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
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class StreamingAsrOrchestrator implements SpeechRecognizerEngine {
    private static final String TAG = "ASR_PIPELINE";
    private static final String PERF_TAG = "ASR_PERF";
    private static final int LIVE_MIN_PARTIAL_FEATURE_DELTA = 1;
    private static final int SAMPLE_MIN_PARTIAL_FEATURE_DELTA = 8;
    private static final int PHASE3_LIVE_FIRST_PARTIAL_FEATURE_DELTA = 1;
    private static final int PHASE3_SAMPLE_FIRST_PARTIAL_FEATURE_DELTA = 4;
    private static final long SAMPLE_MIN_PARTIAL_INTERVAL_MS = 1_000L;
    private static final long PHASE3_LIVE_FIRST_PARTIAL_INTERVAL_MS = 120L;
    private static final long PHASE3_SAMPLE_FIRST_PARTIAL_INTERVAL_MS = 400L;

    private final Context appContext;
    private final BackpressurePolicy backpressurePolicy;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object queueLock = new Object();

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
    private Queue<AudioFrame> queue;
    private long lastPartialEmitAt = 0L;
    private StreamingPerfTracker perfTracker;

    private enum PartialEmissionMode {
        LIVE_REALTIME,
        SAMPLE_THROTTLED,
        FINAL_ONLY
    }

    public StreamingAsrOrchestrator(Context context, BackpressurePolicy backpressurePolicy) {
        this.appContext = context.getApplicationContext();
        this.backpressurePolicy = backpressurePolicy;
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
        flushFinalSegment();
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
        flushFinalSegment();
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
            List<AudioFrame> frames = SampleAudioFrameExtractor.extractFramesFromAsset(
                    appContext,
                    assetPath,
                    config.asr.audio.sampleRate,
                    config.asr.audio.chunkMs
            );
            runExternalFrames(frames, PartialEmissionMode.SAMPLE_THROTTLED);
        } catch (Exception e) {
            emit(new RecognitionEvent.Error("SAMPLE_DECODE_FAILED", e.getMessage(), e));
        }
    }

    private void startPipelineWorker() {
        if (pipelineExecutor != null) {
            pipelineExecutor.shutdownNow();
        }
        pipelineExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "asr-pipeline-worker");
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
            flushFinalSegment();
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
        if (config.asr.inference.enablePhase3 && firstPartialPending) {
            minIntervalMs = partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED
                    ? PHASE3_SAMPLE_FIRST_PARTIAL_INTERVAL_MS
                    : Math.min(config.asr.inference.emitPartialIntervalMs, PHASE3_LIVE_FIRST_PARTIAL_INTERVAL_MS);
            minNewFeatureFrames = partialEmissionMode == PartialEmissionMode.SAMPLE_THROTTLED
                    ? PHASE3_SAMPLE_FIRST_PARTIAL_FEATURE_DELTA
                    : PHASE3_LIVE_FIRST_PARTIAL_FEATURE_DELTA;
        }

        if (throttleClockMs - lastPartialEmitAt < minIntervalMs || !inference.hasPartialWork(minNewFeatureFrames)) {
            return;
        }

        long partialStartedAtMs = SystemClock.elapsedRealtime();
        DecodedTokensResult partialTokens = inference.decodePartial();
        DecodeResult partial = postProcessDecode(partialTokens, shouldPostProcessPartial());
        long partialTotalMs = SystemClock.elapsedRealtime() - partialStartedAtMs;
        String partialText = partial.text == null ? "" : partial.text.trim();
        if (!partialText.isEmpty()) {
            emit(new RecognitionEvent.PartialResult(partial.text, partial.tokens));
            lastPartialEmitAt = throttleClockMs;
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

    private void flushFinalSegment() {
        if (segmentAssembler == null || segmentAssembler.isEmpty()) {
            if (inference != null) {
                inference.resetSegment();
            }
            return;
        }
        long finalStartedAtMs = SystemClock.elapsedRealtime();
        DecodeResult result = postProcessDecode(inference.finalizeSegment(), true);
        long finalTotalMs = SystemClock.elapsedRealtime() - finalStartedAtMs;
        if (perfTracker != null) {
            perfTracker.recordFinalResult(SystemClock.elapsedRealtime(), finalTotalMs);
        }
        emit(new RecognitionEvent.FinalResult(result.text, result.tokens));
        segmentAssembler.clear();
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

    private void releasePipelineOnly() {
        if (pipelineExecutor != null) {
            pipelineExecutor.shutdownNow();
            pipelineExecutor = null;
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

    private void beginPerfRun(String runLabel) {
        StreamingPerfTracker.clearLatestSnapshot();
        perfTracker = new StreamingPerfTracker(runLabel);
        perfTracker.markRunStarted(SystemClock.elapsedRealtime());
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
}
