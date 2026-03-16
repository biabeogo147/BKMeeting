package com.navis.bkacs.asr.api;

import android.media.MediaRecorder;

public class RecognizerConfig {
    public final AudioConfig audio;
    public final PreprocessConfig preprocess;
    public final PipelineConfig pipeline;
    public final VadConfig vad;
    public final InferenceConfig inference;
    public final ModelConfig model;
    public final PostProcessConfig postProcess;

    public RecognizerConfig() {
        this(new AudioConfig(), new PreprocessConfig(), new PipelineConfig(), new VadConfig(), new InferenceConfig(), new ModelConfig(), new PostProcessConfig());
    }

    public RecognizerConfig(
            AudioConfig audio,
            PreprocessConfig preprocess,
            PipelineConfig pipeline,
            VadConfig vad,
            InferenceConfig inference,
            ModelConfig model,
            PostProcessConfig postProcess
    ) {
        this.audio = audio;
        this.preprocess = preprocess;
        this.pipeline = pipeline;
        this.vad = vad;
        this.inference = inference;
        this.model = model;
        this.postProcess = postProcess;
    }

    public static class PostProcessConfig {
        public final boolean enabled;
        public final int windowTokenCount;
        public final ModelConfig model;

        public PostProcessConfig() {
            this(true, 24, new ModelConfig());
        }

        public PostProcessConfig(boolean enabled, int windowTokenCount, ModelConfig model) {
            this.enabled = enabled;
            this.windowTokenCount = windowTokenCount;
            this.model = model == null ? new ModelConfig() : model;
        }

        public static class ModelConfig {
            public final String modelName;
            public final String source;
            public final String localPath;

            public ModelConfig() {
                this(
                        "dragonSwing/vibert-capu",
                        "https://huggingface.co/dragonSwing/vibert-capu",
                        "assets://postprocess/vibert-capu"
                );
            }

            public ModelConfig(String modelName, String source, String localPath) {
                this.modelName = modelName;
                this.source = source;
                this.localPath = localPath;
            }
        }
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
        public final String assetsModelDir;
        public final String encoderFileName;
        public final String decoderFileName;
        public final String joinerFileName;
        public final String bpeFileName;
        public final String localModelSubdir;

        public ModelConfig() {
            this(
                    "zipformer/fp32",
                    "zipformer",
                    "encoder-epoch-20-avg-10.onnx",
                    "decoder-epoch-20-avg-10.onnx",
                    "joiner-epoch-20-avg-10.onnx",
                    "tokens.txt",
                    "models"
            );
        }

        public ModelConfig(
                String modelName,
                String assetsModelDir,
                String encoderFileName,
                String decoderFileName,
                String joinerFileName,
                String bpeFileName,
                String localModelSubdir
        ) {
            this.modelName = modelName;
            this.assetsModelDir = assetsModelDir;
            this.encoderFileName = encoderFileName;
            this.decoderFileName = decoderFileName;
            this.joinerFileName = joinerFileName;
            this.bpeFileName = bpeFileName;
            this.localModelSubdir = localModelSubdir;
        }
    }
}
