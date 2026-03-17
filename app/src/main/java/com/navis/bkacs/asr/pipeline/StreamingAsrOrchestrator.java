package com.navis.bkacs.asr.pipeline;

import android.content.Context;
import android.util.Log;

import com.navis.bkacs.asr.api.RecognitionEvent;
import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.api.RecognizerState;
import com.navis.bkacs.asr.api.SpeechRecognizerEngine;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.AudioPreprocessor;
import com.navis.bkacs.asr.audio.MicrophoneCapturer;
import com.navis.bkacs.asr.model.DecodeResult;
import com.navis.bkacs.asr.model.OnnxSessionManager;
import com.navis.bkacs.asr.model.StreamingInferenceEngine;
import com.navis.bkacs.asr.vad.SegmentAssembler;
import com.navis.bkacs.asr.vad.VadDecision;
import com.navis.bkacs.asr.vad.WebRtcVadProcessor;
import com.navis.bkacs.model.runtime.ModelPathResolver;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class StreamingAsrOrchestrator implements SpeechRecognizerEngine {
    private static final String TAG = "ASR_PIPELINE";

    private final Context appContext;
    private final BackpressurePolicy backpressurePolicy;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object queueLock = new Object();

    private RecognizerConfig config = new RecognizerConfig();
    private RecognitionListener listener;
    private AudioPreprocessor preprocessor;
    private MicrophoneCapturer microphone;
    private WebRtcVadProcessor vad;
    private SegmentAssembler segmentAssembler;
    private StreamingInferenceEngine inference;
    private ModelPathResolver modelPathResolver;
    private final OnnxSessionManager sessionManager = new OnnxSessionManager();

    private ExecutorService pipelineExecutor;
    private Queue<AudioFrame> queue;
    private long lastPartialEmitAt = 0L;

    public StreamingAsrOrchestrator(Context context, BackpressurePolicy backpressurePolicy) {
        this.appContext = context.getApplicationContext();
        this.backpressurePolicy = backpressurePolicy;
    }

    @Override
    public void initialize(RecognizerConfig config) {
        this.config = config;
        this.preprocessor = new AudioPreprocessor(config.preprocess);
        this.microphone = new MicrophoneCapturer(config.audio, this::enqueueFrame);
        this.vad = new WebRtcVadProcessor(config.vad);
        this.segmentAssembler = new SegmentAssembler();
        this.modelPathResolver = new ModelPathResolver(appContext, config.model);
        this.queue = new ArrayDeque<>(config.inference.maxBufferedChunks);

        try {
            ModelPathResolver.ResolvedModelPaths paths = modelPathResolver.resolveModelPaths();
            sessionManager.load(paths, config.inference);
            Log.i(TAG, "ONNX loaded from: " + config.model.modelName);
            this.inference = new StreamingInferenceEngine(appContext, config.inference, config.model, config.postProcess, sessionManager.isLoaded(), sessionManager);
        } catch (Exception e) {
            emit(new RecognitionEvent.Error("MODEL_LOAD_FAILED", e.getMessage(), e));
            Log.w(TAG, "Model load failed", e);
            try {
                this.inference = new StreamingInferenceEngine(appContext, config.inference, config.model, config.postProcess, false, sessionManager);
            } catch (Exception e2) {
                this.inference = null;
                Log.e(TAG, "Failed to create inference engine", e2);
            }
        }

        startPipelineWorker();
        emit(new RecognitionEvent.StateChanged(RecognizerState.INITIALIZED));
    }

    @Override
    public void start() {
        if (running.get()) {
            return;
        }
        running.set(true);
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
    }

    @Override
    public void release() {
        stop();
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
        sessionManager.close();
        emit(new RecognitionEvent.StateChanged(RecognizerState.RELEASED));
    }

    @Override
    public void setListener(RecognitionListener listener) {
        this.listener = listener;
    }

    public void runExternalFrames(Iterable<AudioFrame> frames) {
        if (frames == null || preprocessor == null || vad == null || inference == null) {
            return;
        }
        emit(new RecognitionEvent.StateChanged(RecognizerState.RUNNING));
        for (AudioFrame frame : frames) {
            if (frame != null) {
                processFrame(frame);
            }
        }
        flushFinalSegment();
        emit(new RecognitionEvent.StateChanged(RecognizerState.STOPPED));
    }


    public void updatePostProcessModel(RecognizerConfig.PostProcessConfig.ModelConfig modelConfig) {
        if (inference != null) {
            inference.updatePostProcessModel(modelConfig);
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
                processFrame(frame);
            }
        });
    }

    private void processFrame(AudioFrame frame) {
        AudioFrame processed = preprocessor.process(frame);

        if (!config.pipeline.enableVad) {
            segmentAssembler.append(processed);
            inference.acceptAudioChunk(processed);
            maybeEmitPartial(processed.captureTimeMs);
            return;
        }

        VadDecision decision = vad.process(processed);
        if (decision == VadDecision.SPEECH) {
            segmentAssembler.append(processed);
            inference.acceptAudioChunk(processed);
            maybeEmitPartial(processed.captureTimeMs);
        } else if (decision == VadDecision.END_OF_SEGMENT) {
            flushFinalSegment();
        }
    }

    private void enqueueFrame(AudioFrame frame) {
        synchronized (queueLock) {
            if (queue.size() >= config.inference.maxBufferedChunks) {
                if (backpressurePolicy == BackpressurePolicy.DROP_OLDEST) {
                    queue.poll();
                } else {
                    return;
                }
            }
            queue.offer(frame);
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

    private void maybeEmitPartial(long nowMs) {
        if (nowMs - lastPartialEmitAt < config.inference.emitPartialIntervalMs) {
            return;
        }
        DecodeResult partial = inference.decodePartial();
        if (!partial.text.isEmpty()) {
            emit(new RecognitionEvent.PartialResult(partial.text, partial.tokens));
            lastPartialEmitAt = nowMs;
        }
    }

    private void flushFinalSegment() {
        if (segmentAssembler == null || segmentAssembler.isEmpty()) {
            if (inference != null) {
                inference.resetSegment();
            }
            return;
        }
        DecodeResult result = inference.finalizeSegment();
        emit(new RecognitionEvent.FinalResult(result.text, result.tokens));
        segmentAssembler.clear();
    }

    private void emit(RecognitionEvent event) {
        RecognitionListener l = listener;
        if (l != null) {
            l.onEvent(event);
        }
    }
}
