package com.navis.bkacs.asr.api;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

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
                        inferNode.optInt("interOpThreads", fallback.asr.inference.interOpThreads)
                );
            }

            JSONObject postNode = root.optJSONObject("postProcess");
            com.navis.bkacs.postprocess.api.PostProcessConfig postProcess = fallback.postProcess;
            if (postNode != null) {
                postProcess = new com.navis.bkacs.postprocess.api.PostProcessConfig(
                        postNode.optBoolean("enabled", postProcess.enabled),
                        postNode.optInt("windowTokenCount", postProcess.windowTokenCount),
                        postProcess.model
                );
            }

            return new RecognitionSessionConfig(
                    new AsrConfig(
                    fallback.asr.audio,
                    fallback.asr.preprocess,
                    pipeline,
                    vad,
                    inference,
                    fallback.asr.model
                    ),
                    postProcess
            );
        } catch (Exception e) {
            Log.w(TAG, "Cannot load config from asset: " + assetPath, e);
            return fallback;
        }
    }

    public static RecognizerConfig loadLegacyFromAssets(Context context, String assetPath, RecognizerConfig fallback) {
        return loadFromAssets(context, assetPath, RecognitionSessionConfig.fromLegacyConfig(fallback)).toLegacyConfig();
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
}
