package com.navis.bkacs.postprocess.runtime;

import android.content.Context;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.runtime.BenchmarkConfigOverrides;
import com.navis.bkacs.runtime.DefaultLaneSelector;
import com.navis.bkacs.runtime.QnnInstrumentationTestSupport;
import com.navis.bkacs.runtime.RuntimeConfig;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;
import com.navis.bkacs.runtime.RuntimeLaneDecision;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.catalog.PunctuationModelCatalog;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class VpcdPerfInstrumentationTest {
    private static final String TAG = "VPCD_PERF";

    @Test
    public void runGoldenSamples_reportsPunctuationOnlyMetrics() throws Exception {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.os.Bundle arguments = InstrumentationRegistry.getArguments();
        RuntimeLaneDecision laneDecision = DefaultLaneSelector.select(new RuntimeEnvironmentDetector().detect());
        PostProcessConfig.ModelConfig defaultModelConfig =
                PunctuationModelCatalog.requireNamespace(laneDecision.punctuationNamespace).config;

        PostProcessConfig.ModelConfig modelConfig = BenchmarkConfigOverrides.readModelConfig(
                arguments,
                defaultModelConfig
        );
        List<QnnInstrumentationTestSupport.GoldenSample> samples =
                QnnInstrumentationTestSupport.readGoldenSamples(modelConfig.assetsBundleDir + "/golden_samples.jsonl");
        Assert.assertFalse("expected VPCD golden samples", samples.isEmpty());
        PostProcessConfig.StrategyConfig strategyConfig = BenchmarkConfigOverrides.readStrategyConfig(
                arguments,
                PostProcessConfig.StrategyConfig.defaultsForWindow(24)
        );
        PostProcessConfig config = new PostProcessConfig(
                true,
                24,
                modelConfig,
                new RuntimeConfig(),
                strategyConfig
        );
        String label = BenchmarkConfigOverrides.readLabel(arguments, "VpcdPerfInstrumentationTest");
        boolean allowQualityDrift = BenchmarkConfigOverrides.allowQualityDrift(arguments);

        long sessionStartedAtNs = System.nanoTime();
        PunctuationRuntime runtime = new PunctuationRuntime(appContext, config);
        long sessionInitMs = nanosToMillis(System.nanoTime() - sessionStartedAtNs);

        List<Long> processSamplesMs = new ArrayList<>();
        int exactMatchCount = 0;
        int outputChangedCount = 0;
        boolean canonicalExactMatch = false;

        try {
            int canonicalIndex = resolveCanonicalIndex(samples);
            for (int index = 0; index < samples.size(); index++) {
                QnnInstrumentationTestSupport.GoldenSample sample = samples.get(index);
                long startedAtNs = System.nanoTime();
                String actual = runtime.process(new DecodedTokensResult(
                        Collections.emptyList(),
                        sample.rawText,
                        Collections.emptyList()
                ));
                long processMs = nanosToMillis(System.nanoTime() - startedAtNs);
                processSamplesMs.add(processMs);

                String normalizedActual = normalizeText(actual);
                String normalizedExpected = normalizeText(sample.expectedOutput);
                String normalizedRaw = normalizeText(sample.rawText);
                boolean exactMatch = normalizedActual.equals(normalizedExpected);
                if (exactMatch) {
                    exactMatchCount++;
                }
                if (!normalizedActual.equals(normalizedRaw)) {
                    outputChangedCount++;
                }
                if (index == canonicalIndex) {
                    canonicalExactMatch = exactMatch;
                }

                Assert.assertFalse("unexpected empty punctuation output", normalizedActual.isEmpty());
            }
        } finally {
            runtime.release();
        }

        long medianProcessMs = percentile(processSamplesMs, 0.5d);
        long p95ProcessMs = percentile(processSamplesMs, 0.95d);

        JSONObject payload = new JSONObject();
        payload.put("sampleCount", samples.size());
        payload.put("label", label);
        payload.put("strategyMode", config.strategy.mode.name());
        payload.put("tailWindowTokenCount", config.strategy.tailWindowTokenCount);
        payload.put("chunkTokenCount", config.strategy.chunkTokenCount);
        payload.put("chunkOverlapTokenCount", config.strategy.chunkOverlapTokenCount);
        payload.put("fastPromoteTailTokenCount", config.strategy.fastPromoteTailTokenCount);
        payload.put("modelNamespace", config.model.assetsBundleDir);
        payload.put("sessionInitMs", sessionInitMs);
        payload.put("medianProcessMs", medianProcessMs);
        payload.put("p95ProcessMs", p95ProcessMs);
        payload.put("exactMatchCount", exactMatchCount);
        payload.put("outputChangedCount", outputChangedCount);
        payload.put("canonicalExactMatch", canonicalExactMatch);
        JSONArray perSample = new JSONArray();
        for (Long value : processSamplesMs) {
            perSample.put(value == null ? 0L : value.longValue());
        }
        payload.put("processSamplesMs", perSample);
        Log.i(TAG, payload.toString());

        Assert.assertTrue("sessionInitMs should be >= 0", sessionInitMs >= 0L);
        Assert.assertTrue("medianProcessMs should be >= 0", medianProcessMs >= 0L);
        Assert.assertTrue("p95ProcessMs should be >= medianProcessMs", p95ProcessMs >= medianProcessMs);
        Assert.assertTrue("expected punctuation output to differ from raw text for at least one sample", outputChangedCount > 0);
        if (!allowQualityDrift) {
            Assert.assertTrue("expected at least one exact golden match", exactMatchCount > 0);
            Assert.assertTrue("expected canonical sample to match golden output", canonicalExactMatch);
        }
    }

    private static int resolveCanonicalIndex(List<QnnInstrumentationTestSupport.GoldenSample> samples) {
        for (int index = 0; index < samples.size(); index++) {
            String normalized = normalizeText(samples.get(index).rawText).toLowerCase();
            if (normalized.startsWith("chào các bạn hôm nay")) {
                return index;
            }
        }
        return 0;
    }

    private static String normalizeText(String rawText) {
        if (rawText == null) {
            return "";
        }
        return rawText.trim().replaceAll("\\s+", " ");
    }

    private static long percentile(List<Long> values, double quantile) {
        if (values == null || values.isEmpty()) {
            return 0L;
        }
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        if (sorted.size() == 1) {
            return sorted.get(0);
        }
        int position = (int) Math.round((sorted.size() - 1) * quantile);
        position = Math.max(0, Math.min(sorted.size() - 1, position));
        return sorted.get(position);
    }

    private static long nanosToMillis(long nanos) {
        return Math.max(0L, Math.round(nanos / 1_000_000.0d));
    }
}
