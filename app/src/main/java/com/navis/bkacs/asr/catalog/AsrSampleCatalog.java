package com.navis.bkacs.asr.catalog;

import android.content.Context;
import android.content.res.AssetManager;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelbundle.ModelBundleAssetResolver;
import com.navis.bkacs.modelbundle.ModelBundleConfig;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.modelbundle.ModelBundlePaths;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AsrSampleCatalog {
    private static final int PREVIEW_WORD_LIMIT = 5;

    private AsrSampleCatalog() {
    }

    public static List<SampleOption> load(Context context, AsrConfig.ModelConfig modelConfig) {
        Context appContext = context == null ? null : context.getApplicationContext();
        if (appContext == null || modelConfig == null || !modelConfig.isBundleBacked()) {
            return fallbackOptions();
        }

        try {
            ModelBundlePaths bundlePaths = new ModelBundleAssetResolver(
                    appContext,
                    new ModelBundleConfig(
                            modelConfig.modelName,
                            modelConfig.assetsBundleDir,
                            modelConfig.bundleManifestFileName,
                            modelConfig.localModelSubdir
                    )
            ).resolve();
            ModelBundleManifest manifest = bundlePaths.manifest;
            String sampleManifestFile = manifest.findFixture("sample_manifest");
            if (isBlank(sampleManifestFile)) {
                return fallbackOptions();
            }
            String expectedOutputsFile = manifest.findFixture("expected_outputs");
            List<String> sampleManifestLines = readAssetLines(
                    appContext.getAssets(),
                    ModelBundleAssetResolver.buildAssetPath(modelConfig.assetsBundleDir, sampleManifestFile)
            );
            List<String> expectedOutputLines = isBlank(expectedOutputsFile)
                    ? Collections.emptyList()
                    : readAssetLines(
                    appContext.getAssets(),
                    ModelBundleAssetResolver.buildAssetPath(modelConfig.assetsBundleDir, expectedOutputsFile)
            );
            List<SampleOption> options = fromBundleFixtures(manifest, sampleManifestLines, expectedOutputLines);
            return options.isEmpty() ? fallbackOptions() : options;
        } catch (Exception ignored) {
            return fallbackOptions();
        }
    }

    public static List<SampleOption> fromBundleFixtures(
            ModelBundleManifest manifest,
            List<String> sampleManifestLines,
            List<String> expectedOutputLines
    ) {
        if (manifest == null || sampleManifestLines == null || sampleManifestLines.isEmpty()) {
            return fallbackOptions();
        }

        Map<String, String> previewsBySampleId = new LinkedHashMap<>();
        if (expectedOutputLines != null) {
            for (String line : expectedOutputLines) {
                JsonObject payload = parseJsonObject(line);
                if (payload == null) {
                    continue;
                }
                String sampleId = readString(payload, "sample_id");
                if (isBlank(sampleId)) {
                    continue;
                }
                previewsBySampleId.put(sampleId, buildPreview(readString(payload, "text")));
            }
        }

        List<SampleOption> options = new ArrayList<>();
        int index = 0;
        for (String line : sampleManifestLines) {
            JsonObject payload = parseJsonObject(line);
            if (payload == null) {
                continue;
            }
            String sampleId = readString(payload, "sample_id");
            String audioPath = normalizeAssetPath(readString(payload, "audio_path"));
            if (isBlank(sampleId) || isBlank(audioPath)) {
                continue;
            }
            String preview = previewsBySampleId.get(sampleId);
            options.add(new SampleOption(
                    sampleId,
                    audioPath,
                    buildDisplayLabel(index++, preview, sampleId)
            ));
        }
        return options.isEmpty() ? fallbackOptions() : Collections.unmodifiableList(options);
    }

    static String buildDisplayLabel(int index, String preview, String sampleId) {
        String suffix = isBlank(preview) ? sampleId : preview;
        return String.format(Locale.US, "S%02d - %s", index + 1, suffix);
    }

    private static String buildPreview(String rawText) {
        String normalized = rawText == null ? "" : rawText.replace('▁', ' ').replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) {
            return "";
        }
        String[] words = normalized.split(" ");
        int count = Math.min(PREVIEW_WORD_LIMIT, words.length);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                builder.append(' ');
            }
            builder.append(words[i]);
        }
        if (words.length > PREVIEW_WORD_LIMIT) {
            builder.append("...");
        }
        return builder.toString();
    }

    private static List<String> readAssetLines(AssetManager assetManager, String assetPath) throws Exception {
        List<String> lines = new ArrayList<>();
        try (InputStream inputStream = assetManager.open(assetPath);
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    lines.add(line);
                }
            }
        }
        return lines;
    }

    private static JsonObject parseJsonObject(String line) {
        if (isBlank(line)) {
            return null;
        }
        try {
            return JsonParser.parseString(line).getAsJsonObject();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String readString(JsonObject payload, String key) {
        if (payload == null || payload.get(key) == null || payload.get(key).isJsonNull()) {
            return "";
        }
        try {
            return payload.get(key).getAsString();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String normalizeAssetPath(String assetPath) {
        String normalized = assetPath == null ? "" : assetPath.trim();
        if (normalized.startsWith("assets/")) {
            return normalized.substring("assets/".length());
        }
        return normalized;
    }

    private static List<SampleOption> fallbackOptions() {
        return Collections.unmodifiableList(List.of(
                new SampleOption("sample-1", "speech/sample-1.mp3", "S01 - sample-1")
        ));
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static final class SampleOption {
        public final String sampleId;
        public final String assetPath;
        public final String displayLabel;

        public SampleOption(String sampleId, String assetPath, String displayLabel) {
            this.sampleId = sampleId == null ? "" : sampleId;
            this.assetPath = assetPath == null ? "" : assetPath;
            this.displayLabel = displayLabel == null ? "" : displayLabel;
        }

        @Override
        public String toString() {
            return displayLabel;
        }
    }
}
