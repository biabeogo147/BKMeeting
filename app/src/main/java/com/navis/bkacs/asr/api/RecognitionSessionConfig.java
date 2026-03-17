package com.navis.bkacs.asr.api;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

public class RecognitionSessionConfig {
    public final AsrConfig asr;
    public final PostProcessConfig postProcess;

    public RecognitionSessionConfig() {
        this(new AsrConfig(), new PostProcessConfig());
    }

    public RecognitionSessionConfig(AsrConfig asr, PostProcessConfig postProcess) {
        this.asr = asr == null ? new AsrConfig() : asr;
        this.postProcess = postProcess == null ? new PostProcessConfig() : postProcess;
    }

    public RecognizerConfig toLegacyConfig() {
        return new RecognizerConfig(
                new RecognizerConfig.AudioConfig(asr.audio.sampleRate, asr.audio.channels, asr.audio.chunkMs, asr.audio.audioSource),
                new RecognizerConfig.PreprocessConfig(asr.preprocess.enableAec, asr.preprocess.enableNs, asr.preprocess.enableAgc),
                new RecognizerConfig.PipelineConfig(asr.pipeline.enableVad),
                new RecognizerConfig.VadConfig(asr.vad.silenceDurationMs, asr.vad.speechDurationMs),
                new RecognizerConfig.InferenceConfig(
                        asr.inference.enableTokenTimestamps,
                        asr.inference.emitPartialIntervalMs,
                        asr.inference.maxBufferedChunks,
                        asr.inference.intraOpThreads,
                        asr.inference.interOpThreads
                ),
                new RecognizerConfig.ModelConfig(
                        asr.model.modelName,
                        asr.model.assetsModelDir,
                        asr.model.encoderFileName,
                        asr.model.decoderFileName,
                        asr.model.joinerFileName,
                        asr.model.bpeFileName,
                        asr.model.localModelSubdir
                ),
                new RecognizerConfig.PostProcessConfig(
                        postProcess.enabled,
                        postProcess.windowTokenCount,
                        new RecognizerConfig.PostProcessConfig.ModelConfig(
                                postProcess.model.modelName,
                                postProcess.model.localPath
                        )
                )
        );
    }

    public static RecognitionSessionConfig fromLegacyConfig(RecognizerConfig legacyConfig) {
        RecognizerConfig safeConfig = legacyConfig == null ? new RecognizerConfig() : legacyConfig;
        return new RecognitionSessionConfig(
                new AsrConfig(
                        new AsrConfig.AudioConfig(
                                safeConfig.audio.sampleRate,
                                safeConfig.audio.channels,
                                safeConfig.audio.chunkMs,
                                safeConfig.audio.audioSource
                        ),
                        new AsrConfig.PreprocessConfig(
                                safeConfig.preprocess.enableAec,
                                safeConfig.preprocess.enableNs,
                                safeConfig.preprocess.enableAgc
                        ),
                        new AsrConfig.PipelineConfig(safeConfig.pipeline.enableVad),
                        new AsrConfig.VadConfig(
                                safeConfig.vad.silenceDurationMs,
                                safeConfig.vad.speechDurationMs
                        ),
                        new AsrConfig.InferenceConfig(
                                safeConfig.inference.enableTokenTimestamps,
                                safeConfig.inference.emitPartialIntervalMs,
                                safeConfig.inference.maxBufferedChunks,
                                safeConfig.inference.intraOpThreads,
                                safeConfig.inference.interOpThreads
                        ),
                        new AsrConfig.ModelConfig(
                                safeConfig.model.modelName,
                                safeConfig.model.assetsModelDir,
                                safeConfig.model.encoderFileName,
                                safeConfig.model.decoderFileName,
                                safeConfig.model.joinerFileName,
                                safeConfig.model.bpeFileName,
                                safeConfig.model.localModelSubdir
                        )
                ),
                new PostProcessConfig(
                        safeConfig.postProcess.enabled,
                        safeConfig.postProcess.windowTokenCount,
                        new PostProcessConfig.ModelConfig(
                                safeConfig.postProcess.model.modelName,
                                safeConfig.postProcess.model.localPath
                        )
                )
        );
    }
}
