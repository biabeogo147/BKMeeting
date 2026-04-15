package com.navis.bkacs.postprocess.tokenizer;

import android.content.Context;
import android.content.res.AssetManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class OrtPunctuationTokenizerParityTest {
    private static final String FIXTURE_ASSET_DIR = "postprocess/punctuation/vpcd";
    private static final String[] FIXTURE_FILES = new String[]{
            "bundle_manifest.json",
            "tokenizer.encode.onnx",
            "tokenizer.decode.onnx",
            "tokenizer.to_model_id_map.json",
            "tokenizer.from_model_id_map.json",
            "golden_samples.jsonl"
    };

    private File runtimeDir;
    private OrtTokenizerSessionManager sessionManager;
    private OrtPunctuationTokenizer tokenizer;
    private ModelBundleManifest manifest;

    @Before
    public void setUp() throws Exception {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Context instrumentationContext = InstrumentationRegistry.getInstrumentation().getContext();

        runtimeDir = new File(appContext.getFilesDir(), "androidTest/punctuation/vpcd");
        deleteRecursively(runtimeDir);
        if (!runtimeDir.exists() && !runtimeDir.mkdirs()) {
            throw new IllegalStateException("Cannot create runtime dir: " + runtimeDir.getAbsolutePath());
        }

        copyFixtures(instrumentationContext.getAssets(), runtimeDir);

        String manifestPath = filePath("bundle_manifest.json");
        manifest = ModelBundleManifest.fromPath(manifestPath);

        sessionManager = new OrtTokenizerSessionManager();
        sessionManager.load(new PunctuationModelPathResolver.ResolvedModelPaths(
                manifestPath,
                manifest,
                filePath(manifest.requireArtifact("model")),
                filePath(manifest.requireArtifact("tokenizer_encode")),
                filePath(manifest.requireArtifact("tokenizer_decode")),
                filePath(manifest.requireArtifact("tokenizer_to_model_id_map")),
                filePath(manifest.requireArtifact("model_to_tokenizer_id_map"))
        ), null);

        tokenizer = new OrtPunctuationTokenizer(
                manifest,
                sessionManager,
                filePath(manifest.requireArtifact("tokenizer_to_model_id_map")),
                filePath(manifest.requireArtifact("model_to_tokenizer_id_map"))
        );
    }

    @After
    public void tearDown() {
        if (sessionManager != null) {
            sessionManager.close();
        }
        deleteRecursively(runtimeDir);
    }

    @Test
    public void encode_matchesGoldenSampleInputIds() throws Exception {
        List<GoldenSample> samples = readGoldenSamples(new File(runtimeDir, "golden_samples.jsonl"));

        Assert.assertFalse("golden sample set must not be empty", samples.isEmpty());

        for (GoldenSample sample : samples) {
            long[] actual = tokenizer.encode(sample.rawText, manifest.metadataInt("max_source_length", 1024));
            Assert.assertArrayEquals("raw_text=" + sample.rawText, sample.inputIds, actual);
        }
    }

    private void copyFixtures(AssetManager assetManager, File destinationDir) throws Exception {
        for (String fileName : FIXTURE_FILES) {
            File outputFile = new File(destinationDir, fileName);
            try (InputStream inputStream = assetManager.open(FIXTURE_ASSET_DIR + "/" + fileName);
                 FileOutputStream outputStream = new FileOutputStream(outputFile)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, read);
                }
            }
        }
    }

    private String filePath(String fileName) {
        return new File(runtimeDir, fileName).getAbsolutePath();
    }

    private static List<GoldenSample> readGoldenSamples(File file) throws Exception {
        List<GoldenSample> samples = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String normalized = line.trim();
                if (normalized.isEmpty()) {
                    continue;
                }

                JSONObject sample = new JSONObject(normalized);
                JSONArray inputIds = sample.getJSONArray("input_ids");
                long[] values = new long[inputIds.length()];
                for (int index = 0; index < inputIds.length(); index++) {
                    values[index] = inputIds.getLong(index);
                }
                samples.add(new GoldenSample(sample.getString("raw_text"), values));
            }
        }
        return samples;
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }

        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }

        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static final class GoldenSample {
        private final String rawText;
        private final long[] inputIds;

        private GoldenSample(String rawText, long[] inputIds) {
            this.rawText = rawText;
            this.inputIds = inputIds;
        }
    }
}
