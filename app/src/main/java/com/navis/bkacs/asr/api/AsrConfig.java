package com.navis.bkacs.asr.api;

import android.media.MediaRecorder;

import com.navis.bkacs.runtime.RuntimeConfig;

public class AsrConfig {
    public final AudioConfig audio;
    public final PreprocessConfig preprocess;
    public final PipelineConfig pipeline;
    public final VadConfig vad;
    public final InferenceConfig inference;
    public final ModelConfig model;
    public final RuntimeConfig runtime;

    public AsrConfig() {
        this(
                new AudioConfig(),
                new PreprocessConfig(),
                new PipelineConfig(),
                new VadConfig(),
                new InferenceConfig(),
                new ModelConfig(),
                new RuntimeConfig()
        );
    }

    public AsrConfig(
            AudioConfig audio,
            PreprocessConfig preprocess,
            PipelineConfig pipeline,
            VadConfig vad,
            InferenceConfig inference,
            ModelConfig model
    ) {
        this(audio, preprocess, pipeline, vad, inference, model, new RuntimeConfig());
    }

    public AsrConfig(
            AudioConfig audio,
            PreprocessConfig preprocess,
            PipelineConfig pipeline,
            VadConfig vad,
            InferenceConfig inference,
            ModelConfig model,
            RuntimeConfig runtime
    ) {
        this.audio = audio;
        this.preprocess = preprocess;
        this.pipeline = pipeline;
        this.vad = vad;
        this.inference = inference;
        this.model = model;
        this.runtime = runtime == null ? new RuntimeConfig() : runtime;
    }

    public static class PipelineConfig {
        public final boolean enableVad;

        public PipelineConfig() {
            this(true);
        }

        public PipelineConfig(boolean enableVad) {
            this.enableVad = enableVad;
        }
    }

    public static class AudioConfig {
        public final int sampleRate;
        public final int channels;
        public final int chunkMs;
        public final int audioSource;

        public AudioConfig() {
            this(16000, 1, 20, MediaRecorder.AudioSource.VOICE_RECOGNITION);
        }

        public AudioConfig(int sampleRate, int channels, int chunkMs, int audioSource) {
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.chunkMs = chunkMs;
            this.audioSource = audioSource;
        }
    }

    public static class PreprocessConfig {
        public final boolean enableAec;
        public final boolean enableNs;
        public final boolean enableAgc;

        public PreprocessConfig() {
            this(false, false, false);
        }

        public PreprocessConfig(boolean enableAec, boolean enableNs, boolean enableAgc) {
            this.enableAec = enableAec;
            this.enableNs = enableNs;
            this.enableAgc = enableAgc;
        }
    }

    public static class VadConfig {
        public final int silenceDurationMs;
        public final int speechDurationMs;

        public VadConfig() {
            this(300, 50);
        }

        public VadConfig(int silenceDurationMs, int speechDurationMs) {
            this.silenceDurationMs = silenceDurationMs;
            this.speechDurationMs = speechDurationMs;
        }
    }

    public static class InferenceConfig {
        public enum PartialDecodeMode {
            BEAM,
            GREEDY;

            public static PartialDecodeMode fromName(String value) {
                if (value == null || value.trim().isEmpty()) {
                    return BEAM;
                }
                for (PartialDecodeMode mode : values()) {
                    if (mode.name().equalsIgnoreCase(value.trim())) {
                        return mode;
                    }
                }
                return BEAM;
            }
        }

        public final boolean enableTokenTimestamps;
        public final boolean enablePhase1;
        public final boolean enablePhase2;
        public final boolean enablePhase3;
        public final boolean enablePhase4;
        public final boolean enablePhase5;
        public final boolean enablePhase6;
        public final int partialBeamSize;
        public final int finalBeamSize;
        public final PartialDecodeMode partialDecodeMode;
        public final int emitPartialIntervalMs;
        public final int maxBufferedChunks;
        public final int intraOpThreads;
        public final int interOpThreads;

        public InferenceConfig() {
            this(true, 200, 80, 2, 1, true, true, true, true, true, true, 1, BEAM_SIZE_DEFAULT, PartialDecodeMode.BEAM);
        }

        public InferenceConfig(boolean enableTokenTimestamps, int emitPartialIntervalMs, int maxBufferedChunks, int intraOpThreads, int interOpThreads) {
            this(enableTokenTimestamps, emitPartialIntervalMs, maxBufferedChunks, intraOpThreads, interOpThreads, true, true, true, true, true, true, 1, BEAM_SIZE_DEFAULT, PartialDecodeMode.BEAM);
        }

        public InferenceConfig(
                boolean enableTokenTimestamps,
                int emitPartialIntervalMs,
                int maxBufferedChunks,
                int intraOpThreads,
                int interOpThreads,
                boolean enablePhase1
        ) {
            this(enableTokenTimestamps, emitPartialIntervalMs, maxBufferedChunks, intraOpThreads, interOpThreads, enablePhase1, true, true, true, true, true, 1, BEAM_SIZE_DEFAULT, PartialDecodeMode.BEAM);
        }

        public InferenceConfig(
                boolean enableTokenTimestamps,
                int emitPartialIntervalMs,
                int maxBufferedChunks,
                int intraOpThreads,
                int interOpThreads,
                boolean enablePhase1,
                boolean enablePhase2
        ) {
            this(enableTokenTimestamps, emitPartialIntervalMs, maxBufferedChunks, intraOpThreads, interOpThreads, enablePhase1, enablePhase2, true, true, true, true, 1, BEAM_SIZE_DEFAULT, PartialDecodeMode.BEAM);
        }

        public InferenceConfig(
                boolean enableTokenTimestamps,
                int emitPartialIntervalMs,
                int maxBufferedChunks,
                int intraOpThreads,
                int interOpThreads,
                boolean enablePhase1,
                boolean enablePhase2,
                boolean enablePhase3,
                boolean enablePhase4,
                int partialBeamSize,
                int finalBeamSize,
                PartialDecodeMode partialDecodeMode
        ) {
            this(
                    enableTokenTimestamps,
                    emitPartialIntervalMs,
                    maxBufferedChunks,
                    intraOpThreads,
                    interOpThreads,
                    enablePhase1,
                    enablePhase2,
                    enablePhase3,
                    enablePhase4,
                    true,
                    true,
                    partialBeamSize,
                    finalBeamSize,
                    partialDecodeMode
            );
        }

        public InferenceConfig(
                boolean enableTokenTimestamps,
                int emitPartialIntervalMs,
                int maxBufferedChunks,
                int intraOpThreads,
                int interOpThreads,
                boolean enablePhase1,
                boolean enablePhase2,
                boolean enablePhase3,
                boolean enablePhase4,
                boolean enablePhase5,
                boolean enablePhase6,
                int partialBeamSize,
                int finalBeamSize,
                PartialDecodeMode partialDecodeMode
        ) {
            this.enableTokenTimestamps = enableTokenTimestamps;
            this.emitPartialIntervalMs = emitPartialIntervalMs;
            this.maxBufferedChunks = maxBufferedChunks;
            this.intraOpThreads = intraOpThreads;
            this.interOpThreads = interOpThreads;
            this.enablePhase1 = enablePhase1;
            this.enablePhase2 = enablePhase2;
            this.enablePhase3 = enablePhase3;
            this.enablePhase4 = enablePhase4;
            this.enablePhase5 = enablePhase5;
            this.enablePhase6 = enablePhase6;
            this.partialBeamSize = Math.max(1, partialBeamSize);
            this.finalBeamSize = Math.max(1, finalBeamSize);
            this.partialDecodeMode = partialDecodeMode == null ? PartialDecodeMode.BEAM : partialDecodeMode;
        }

        private static final int BEAM_SIZE_DEFAULT = 5;
    }

    public static class ModelConfig {
        public final String modelName;
        public final String assetsBundleDir;
        public final String bundleManifestFileName;
        public final String localModelSubdir;

        public ModelConfig() {
            this(
                    "zipformer/fp32",
                    "models/asr/zipformer/fp32",
                    "bundle_manifest.json",
                    "models/asr/zipformer/fp32"
            );
        }

        public ModelConfig(
                String modelName,
                String assetsBundleDir,
                String bundleManifestFileName,
                String localModelSubdir
        ) {
            this.modelName = modelName;
            this.assetsBundleDir = assetsBundleDir;
            this.bundleManifestFileName = bundleManifestFileName;
            this.localModelSubdir = localModelSubdir;
        }

        public boolean isBundleBacked() {
            return !isBlank(assetsBundleDir) && !isBlank(bundleManifestFileName);
        }

        private static boolean isBlank(String value) {
            return value == null || value.trim().isEmpty();
        }
    }
}
