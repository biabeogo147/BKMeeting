package com.navis.bkacs.asr.bundle;

import android.content.Context;
import android.content.res.AssetManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.SampleAudioFrameExtractor;
import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.asr.model.OnnxSessionManager;
import com.navis.bkacs.asr.model.StreamingInferenceEngine;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.runtime.QnnInstrumentationTestSupport;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RunWith(AndroidJUnit4.class)
public class ZipformerBundleParityTest {
    private static final String FIXTURE_ASSET_DIR = "asr/zipformer/fp32";

    private Context appContext;
    private AssetManager instrumentationAssets;
    private AsrConfig.InferenceConfig inferenceConfig;
    private AsrConfig.ModelConfig modelConfig;
    private ModelPathResolver.ResolvedModelPaths resolvedPaths;
    private OnnxSessionManager sessionManager;
    private StreamingInferenceEngine inferenceEngine;

    @Before
    public void setUp() throws Exception {
        appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        instrumentationAssets = InstrumentationRegistry.getInstrumentation().getContext().getAssets();

        inferenceConfig = new AsrConfig.InferenceConfig();
        modelConfig = new AsrConfig.ModelConfig();
        resolvedPaths = new ModelPathResolver(appContext, modelConfig).resolveModelPaths();

        sessionManager = new OnnxSessionManager();
        sessionManager.load(resolvedPaths, inferenceConfig);
        inferenceEngine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                resolvedPaths,
                sessionManager.isLoaded(),
                sessionManager
        );
    }

    @After
    public void tearDown() {
        if (sessionManager != null) {
            sessionManager.close();
        }
    }

    @Test
    public void finalDecode_matchesExpectedOutputs() throws Exception {
        List<SampleSpec> samples = readSampleManifest();
        Map<String, String> expectedOutputs = readExpectedOutputs();

        Assert.assertFalse("sample manifest must not be empty", samples.isEmpty());

        int sampleRate = resolvedPaths.bundleManifest == null
                ? 16000
                : resolvedPaths.bundleManifest.metadataInt("sample_rate", 16000);
        int chunkMs = 20;

        for (SampleSpec sample : samples) {
            String expected = normalizeDecodedText(expectedOutputs.get(sample.sampleId));
            Assert.assertNotNull("missing expected output for " + sample.sampleId, expected);

            inferenceEngine.resetSegment();
            List<AudioFrame> frames = SampleAudioFrameExtractor.extractFramesFromAsset(
                    appContext,
                    normalizeAssetPath(sample.audioPath),
                    sampleRate,
                    chunkMs
            );
            for (AudioFrame frame : frames) {
                inferenceEngine.acceptAudioChunk(frame);
            }

            DecodedTokensResult result = inferenceEngine.finalizeSegment();
            Assert.assertEquals(sample.sampleId, expected, normalizeDecodedText(result.rawText));
        }
    }

    @Test
    public void finalDecode_precompiledBundle_isRunnableAndEmitsUsableTranscriptForSample1() throws Exception {
        Assume.assumeTrue(
                "Requires qnnOfficialArm64 surface with official QNN runtime packaging.",
                QnnInstrumentationTestSupport.isOfficialQnnPackagedSurface()
        );

        AsrConfig.ModelConfig qnnModelConfig = new AsrConfig.ModelConfig(
                "zipformer/precompiled_qnn_onnx",
                "models/asr/zipformer/precompiled_qnn_onnx",
                "bundle_manifest.json",
                "models/asr/zipformer/precompiled_qnn_onnx"
        );

        ModelPathResolver.ResolvedModelPaths qnnResolvedPaths =
                new ModelPathResolver(appContext, qnnModelConfig).resolveModelPaths();

        OnnxSessionManager qnnSessionManager = new OnnxSessionManager();
        try {
            qnnSessionManager.load(qnnResolvedPaths, inferenceConfig);
            StreamingInferenceEngine qnnInferenceEngine = new StreamingInferenceEngine(
                    inferenceConfig,
                    qnnModelConfig,
                    qnnResolvedPaths,
                    qnnSessionManager.isLoaded(),
                    qnnSessionManager
            );

            List<AudioFrame> frames = SampleAudioFrameExtractor.extractFramesFromAsset(
                    appContext,
                    "speech/sample-1.mp3",
                    qnnResolvedPaths.bundleManifest == null
                            ? 16000
                            : qnnResolvedPaths.bundleManifest.metadataInt("sample_rate", 16000),
                    20
            );
            for (AudioFrame frame : frames) {
                qnnInferenceEngine.acceptAudioChunk(frame);
            }

            DecodedTokensResult result = qnnInferenceEngine.finalizeSegment();
            Assert.assertFalse(result.rawText, result.rawText.startsWith("Decode error:"));
            Assert.assertFalse(normalizeDecodedText(result.rawText).isEmpty());
        } finally {
            qnnSessionManager.close();
        }
    }

    private List<SampleSpec> readSampleManifest() throws Exception {
        List<SampleSpec> samples = new ArrayList<>();
        try (InputStream inputStream = instrumentationAssets.open(FIXTURE_ASSET_DIR + "/sample_manifest.jsonl");
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String normalized = line.trim();
                if (normalized.isEmpty()) {
                    continue;
                }
                JSONObject payload = new JSONObject(normalized);
                samples.add(new SampleSpec(
                        payload.getString("sample_id"),
                        payload.getString("audio_path")
                ));
            }
        }
        return samples;
    }

    private Map<String, String> readExpectedOutputs() throws Exception {
        Map<String, String> outputs = new LinkedHashMap<>();
        try (InputStream inputStream = instrumentationAssets.open(FIXTURE_ASSET_DIR + "/expected_outputs.jsonl");
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String normalized = line.trim();
                if (normalized.isEmpty()) {
                    continue;
                }
                JSONObject payload = new JSONObject(normalized);
                outputs.put(payload.getString("sample_id"), payload.getString("text"));
            }
        }
        return outputs;
    }

    private static String normalizeAssetPath(String rawPath) {
        if (rawPath == null) {
            return "";
        }
        return rawPath.startsWith("assets/") ? rawPath.substring("assets/".length()) : rawPath;
    }

    private static String normalizeDecodedText(String rawText) {
        if (rawText == null) {
            return "";
        }
        return rawText
                .replace("▁", " ")
                .replace("â–", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    private static final class SampleSpec {
        private final String sampleId;
        private final String audioPath;

        private SampleSpec(String sampleId, String audioPath) {
            this.sampleId = sampleId;
            this.audioPath = audioPath;
        }
    }
}
