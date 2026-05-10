package com.navis.bkacs.postprocess.runtime;

import android.content.Context;
import android.content.res.AssetManager;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@RunWith(AndroidJUnit4.class)
public class PunctuationBundleGoldenOutputTest {
    private static final String GOLDEN_ASSET_PATH = "models/punctuation/vpcd/vpcd_balanced/golden_samples.jsonl";

    @Test
    public void process_matchesGoldenSamplesFromTargetBundle() throws Exception {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        List<GoldenSample> samples = readGoldenSamples(appContext.getAssets());

        Assert.assertFalse("golden sample list must not be empty", samples.isEmpty());

        PunctuationProcessor processor = new PunctuationProcessor(appContext, new PostProcessConfig());
        try {
            for (GoldenSample sample : samples) {
                String actual = processor.process(new DecodedTokensResult(
                        Collections.emptyList(),
                        sample.rawText,
                        Collections.emptyList()
                ));
                Assert.assertEquals(sample.rawText, sample.expectedOutput, actual);
            }
        } finally {
            processor.release();
        }
    }

    @Test
    public void process_normalizesUppercaseAsrStyleInput() throws Exception {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        List<GoldenSample> samples = readGoldenSamples(appContext.getAssets());

        Assert.assertFalse("golden sample list must not be empty", samples.isEmpty());
        GoldenSample firstSample = samples.get(0);

        PunctuationProcessor processor = new PunctuationProcessor(appContext, new PostProcessConfig());
        try {
            String actual = processor.process(new DecodedTokensResult(
                    Collections.emptyList(),
                    firstSample.rawText.toUpperCase(Locale.ROOT),
                    Collections.emptyList()
            ));
            Assert.assertEquals(firstSample.expectedOutput, actual);
        } finally {
            processor.release();
        }
    }

    private static List<GoldenSample> readGoldenSamples(AssetManager assetManager) throws Exception {
        List<GoldenSample> samples = new ArrayList<>();
        try (InputStream inputStream = assetManager.open(GOLDEN_ASSET_PATH);
             BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String normalized = line.trim();
                if (normalized.isEmpty()) {
                    continue;
                }
                JSONObject payload = new JSONObject(normalized);
                samples.add(new GoldenSample(
                        payload.getString("raw_text"),
                        payload.getString("expected_output")
                ));
            }
        }
        return samples;
    }

    private static final class GoldenSample {
        private final String rawText;
        private final String expectedOutput;

        private GoldenSample(String rawText, String expectedOutput) {
            this.rawText = rawText;
            this.expectedOutput = expectedOutput;
        }
    }
}
