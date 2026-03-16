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

    public static RecognizerConfig loadFromAssets(Context context, String assetPath, RecognizerConfig fallback) {
        if (context == null || assetPath == null || assetPath.isEmpty()) {
            return fallback;
        }

        try (InputStream input = context.getAssets().open(assetPath)) {
            String json = readAll(input);
            JSONObject root = new JSONObject(json);

            JSONObject pipelineNode = root.optJSONObject("pipeline");
            RecognizerConfig.PipelineConfig pipeline = fallback.pipeline;
            if (pipelineNode != null) {
                pipeline = new RecognizerConfig.PipelineConfig(
                        pipelineNode.optBoolean("enableVad", fallback.pipeline.enableVad)
                );
            }

            JSONObject vadNode = root.optJSONObject("vad");
            RecognizerConfig.VadConfig vad = fallback.vad;
            if (vadNode != null) {
                vad = new RecognizerConfig.VadConfig(
                        vadNode.optInt("silenceDurationMs", fallback.vad.silenceDurationMs),
                        vadNode.optInt("speechDurationMs", fallback.vad.speechDurationMs)
                );
            }

            JSONObject inferNode = root.optJSONObject("inference");
            RecognizerConfig.InferenceConfig inference = fallback.inference;
            if (inferNode != null) {
                inference = new RecognizerConfig.InferenceConfig(
                        inferNode.optBoolean("enableTokenTimestamps", fallback.inference.enableTokenTimestamps),
                        inferNode.optInt("emitPartialIntervalMs", fallback.inference.emitPartialIntervalMs),
                        inferNode.optInt("maxBufferedChunks", fallback.inference.maxBufferedChunks),
                        inferNode.optInt("intraOpThreads", fallback.inference.intraOpThreads),
                        inferNode.optInt("interOpThreads", fallback.inference.interOpThreads)
                );
            }

            JSONObject postNode = root.optJSONObject("postProcess");
            RecognizerConfig.PostProcessConfig postProcess = fallback.postProcess;
            if (postNode != null) {
                postProcess = new RecognizerConfig.PostProcessConfig(
                        postNode.optBoolean("enabled", postProcess.enabled),
                        postNode.optInt("windowTokenCount", postProcess.windowTokenCount),
                        postProcess.model
                );
            }

            return new RecognizerConfig(
                    fallback.audio,
                    fallback.preprocess,
                    pipeline,
                    vad,
                    inference,
                    fallback.model,
                    postProcess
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
}
