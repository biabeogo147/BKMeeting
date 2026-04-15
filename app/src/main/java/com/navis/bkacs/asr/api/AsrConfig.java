package com.navis.bkacs.asr.api;

import android.media.MediaRecorder;

public class AsrConfig {
    public final AudioConfig audio;
    public final PreprocessConfig preprocess;
    public final PipelineConfig pipeline;
    public final VadConfig vad;
    public final InferenceConfig inference;
    public final ModelConfig model;

    public AsrConfig() {
        this(
                new AudioConfig(),
                new PreprocessConfig(),
                new PipelineConfig(),
                new VadConfig(),
                new InferenceConfig(),
                new ModelConfig()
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
        this.audio = audio;
        this.preprocess = preprocess;
        this.pipeline = pipeline;
        this.vad = vad;
        this.inference = inference;
        this.model = model;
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
        public final boolean enableTokenTimestamps;
        public final int emitPartialIntervalMs;
        public final int maxBufferedChunks;
        public final int intraOpThreads;
        public final int interOpThreads;

        public InferenceConfig() {
            this(true, 200, 80, 2, 1);
        }

        public InferenceConfig(boolean enableTokenTimestamps, int emitPartialIntervalMs, int maxBufferedChunks, int intraOpThreads, int interOpThreads) {
            this.enableTokenTimestamps = enableTokenTimestamps;
            this.emitPartialIntervalMs = emitPartialIntervalMs;
            this.maxBufferedChunks = maxBufferedChunks;
            this.intraOpThreads = intraOpThreads;
            this.interOpThreads = interOpThreads;
        }
    }

    public static class ModelConfig {
        public final String modelName;
        public final String assetsBundleDir;
        public final String bundleManifestFileName;
        public final String assetsModelDir;
        public final String encoderFileName;
        public final String decoderFileName;
        public final String joinerFileName;
        public final String tokensFileName;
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
            this(
                    modelName,
                    assetsBundleDir,
                    bundleManifestFileName,
                    null,
                    null,
                    null,
                    null,
                    null,
                    localModelSubdir
            );
        }

        public ModelConfig(
                String modelName,
                String assetsModelDir,
                String encoderFileName,
                String decoderFileName,
                String joinerFileName,
                String tokensFileName,
                String localModelSubdir
        ) {
            this(
                    modelName,
                    null,
                    null,
                    assetsModelDir,
                    encoderFileName,
                    decoderFileName,
                    joinerFileName,
                    tokensFileName,
                    localModelSubdir
            );
        }

        private ModelConfig(
                String modelName,
                String assetsBundleDir,
                String bundleManifestFileName,
                String assetsModelDir,
                String encoderFileName,
                String decoderFileName,
                String joinerFileName,
                String tokensFileName,
                String localModelSubdir
        ) {
            this.modelName = modelName;
            this.assetsBundleDir = assetsBundleDir;
            this.bundleManifestFileName = bundleManifestFileName;
            this.assetsModelDir = assetsModelDir;
            this.encoderFileName = encoderFileName;
            this.decoderFileName = decoderFileName;
            this.joinerFileName = joinerFileName;
            this.tokensFileName = tokensFileName;
            this.localModelSubdir = localModelSubdir;
        }

        public boolean isBundleBacked() {
            return !isBlank(assetsBundleDir) && !isBlank(bundleManifestFileName);
        }

        public boolean isLegacyAssetBacked() {
            return !isBlank(assetsModelDir)
                    && !isBlank(encoderFileName)
                    && !isBlank(decoderFileName)
                    && !isBlank(joinerFileName)
                    && !isBlank(tokensFileName);
        }

        private static boolean isBlank(String value) {
            return value == null || value.trim().isEmpty();
        }
    }
}
