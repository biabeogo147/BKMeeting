package com.navis.bkacs.asr.api;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.RuntimeConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class AsrConfigLoader {
    private static final String TAG = "ASR_CONFIG";

    private AsrConfigLoader() {}

    public static RecognitionSessionConfig loadFromAssets(Context context, String assetPath, RecognitionSessionConfig fallback) {
        if (context == null || assetPath == null || assetPath.isEmpty()) {
            return fallback;
        }

        try (InputStream input = context.getAssets().open(assetPath)) {
            String json = readAll(input);
            JSONObject root = new JSONObject(json);

            JSONObject pipelineNode = root.optJSONObject("pipeline");
            AsrConfig.PipelineConfig pipeline = fallback.asr.pipeline;
            if (pipelineNode != null) {
                pipeline = new AsrConfig.PipelineConfig(
                        pipelineNode.optBoolean("enableVad", fallback.asr.pipeline.enableVad)
                );
            }

            JSONObject vadNode = root.optJSONObject("vad");
            AsrConfig.VadConfig vad = fallback.asr.vad;
            if (vadNode != null) {
                vad = new AsrConfig.VadConfig(
                        vadNode.optInt("silenceDurationMs", fallback.asr.vad.silenceDurationMs),
                        vadNode.optInt("speechDurationMs", fallback.asr.vad.speechDurationMs)
                );
            }

            JSONObject inferNode = root.optJSONObject("inference");
            AsrConfig.InferenceConfig inference = fallback.asr.inference;
            if (inferNode != null) {
                inference = new AsrConfig.InferenceConfig(
                        inferNode.optBoolean("enableTokenTimestamps", fallback.asr.inference.enableTokenTimestamps),
                        inferNode.optInt("emitPartialIntervalMs", fallback.asr.inference.emitPartialIntervalMs),
                        inferNode.optInt("maxBufferedChunks", fallback.asr.inference.maxBufferedChunks),
                        inferNode.optInt("intraOpThreads", fallback.asr.inference.intraOpThreads),
                        inferNode.optInt("interOpThreads", fallback.asr.inference.interOpThreads),
                        inferNode.optBoolean("useEncoderOutputLength", fallback.asr.inference.useEncoderOutputLength),
                        inferNode.optBoolean("enableIncrementalPartialDecode", fallback.asr.inference.enableIncrementalPartialDecode),
                        inferNode.optBoolean("enablePartialDecodePolicy", fallback.asr.inference.enablePartialDecodePolicy),
                        inferNode.optBoolean("enablePartialDecodeCoalescing", fallback.asr.inference.enablePartialDecodeCoalescing),
                        inferNode.optBoolean("enableAsynchronousFinalPunctuation", fallback.asr.inference.enableAsynchronousFinalPunctuation),
                        inferNode.optInt("partialBeamSize", fallback.asr.inference.partialBeamSize),
                        inferNode.optInt("finalBeamSize", fallback.asr.inference.finalBeamSize),
                        AsrConfig.InferenceConfig.PartialDecodeMode.fromName(
                                inferNode.optString("partialDecodeMode", fallback.asr.inference.partialDecodeMode.name())
                        )
                );
            }

            JSONObject runtimeNode = root.optJSONObject("runtime");
            RuntimeConfig runtime = fallback.asr.runtime;
            if (runtimeNode != null) {
                runtime = readRuntimeConfig(runtimeNode, fallback.asr.runtime);
            }

            JSONObject uiNode = root.optJSONObject("ui");
            RecognitionSessionConfig.UiConfig ui = fallback.ui;
            if (uiNode != null) {
                ui = new RecognitionSessionConfig.UiConfig(
                        uiNode.optBoolean("liveControlsEnabled", fallback.ui.liveControlsEnabled)
                );
            }

            JSONObject postNode = root.optJSONObject("postProcess");
            com.navis.bkacs.postprocess.api.PostProcessConfig postProcess = fallback.postProcess;
            if (postNode != null) {
                RuntimeConfig postRuntime = postProcess.runtime;
                JSONObject postRuntimeNode = postNode.optJSONObject("runtime");
                if (postRuntimeNode != null) {
                    postRuntime = readRuntimeConfig(postRuntimeNode, postProcess.runtime);
                }
                com.navis.bkacs.postprocess.api.PostProcessConfig.StrategyConfig postStrategy = postProcess.strategy;
                JSONObject strategyNode = postNode.optJSONObject("strategy");
                if (strategyNode != null) {
                    postStrategy = new com.navis.bkacs.postprocess.api.PostProcessConfig.StrategyConfig(
                            com.navis.bkacs.postprocess.api.PostProcessConfig.StrategyConfig.Mode.fromName(
                                    strategyNode.optString("mode", postProcess.strategy.mode.name())
                            ),
                            strategyNode.optInt("tailWindowTokenCount", postProcess.strategy.tailWindowTokenCount),
                            strategyNode.optInt("chunkTokenCount", postProcess.strategy.chunkTokenCount),
                            strategyNode.optInt("chunkOverlapTokenCount", postProcess.strategy.chunkOverlapTokenCount),
                            strategyNode.optInt("fastPromoteTailTokenCount", postProcess.strategy.fastPromoteTailTokenCount)
                    );
                }
                postProcess = new com.navis.bkacs.postprocess.api.PostProcessConfig(
                        postNode.optBoolean("enabled", postProcess.enabled),
                        postNode.optInt("windowTokenCount", postProcess.windowTokenCount),
                        postProcess.model,
                        postRuntime,
                        postStrategy
                );
            }

            return new RecognitionSessionConfig(
                    new AsrConfig(
                            fallback.asr.audio,
                            fallback.asr.preprocess,
                            pipeline,
                            vad,
                            inference,
                            fallback.asr.model,
                            runtime
                    ),
                    postProcess,
                    ui
            );
        } catch (Exception e) {
            Log.w(TAG, "Cannot load config from asset: " + assetPath, e);
            return fallback;
        }
    }

    private static String readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[2048];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toString(StandardCharsets.UTF_8.name());
    }

    private static RuntimeConfig readRuntimeConfig(JSONObject runtimeNode, RuntimeConfig fallback) {
        RuntimeConfig base = fallback == null ? new RuntimeConfig() : fallback;
        return new RuntimeConfig(
                ExecutionMode.fromName(runtimeNode.optString("executionMode", base.executionMode.name())),
                runtimeNode.optString("qnnBackendType", base.qnnBackendType),
                runtimeNode.optString("htpPerformanceMode", base.htpPerformanceMode),
                runtimeNode.optBoolean("enableProfiling", base.enableProfiling)
        );
    }
}
