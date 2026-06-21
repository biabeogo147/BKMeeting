package com.navis.bkacs.runtime;

import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.MainActivity;
import com.navis.bkacs.R;
import com.navis.bkacs.asr.perf.StreamingPerfSnapshot;
import com.navis.bkacs.asr.perf.StreamingPerfTracker;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class CpuCompatLaneSmokeTest {
    private static final long DEFAULT_TIMEOUT_MS = 120_000L;

    private ActivityScenario<MainActivity> scenario;

    @After
    public void tearDown() {
        if (scenario != null) {
            scenario.close();
        }
    }

    @Test
    public void cpuCompatBuild_autoDetectsCpuLane_andRunsSample() {
        StreamingPerfTracker.clearLatestSnapshot();
        Bundle arguments = InstrumentationRegistry.getArguments();
        scenario = ActivityScenario.launch(buildLaunchIntent(arguments));

        waitUntil("engine initialization", activity ->
                "INITIALIZED".equals(text(activity, R.id.tv_state))
        );

        scenario.onActivity(activity -> {
            Spinner asrSpinner = activity.findViewById(R.id.spinner_model);
            Spinner punctuationSpinner = activity.findViewById(R.id.spinner_punctuation_model);
            Spinner sampleSpinner = activity.findViewById(R.id.spinner_sample);
            View liveControls = activity.findViewById(R.id.layout_live_controls);
            Button startButton = activity.findViewById(R.id.btn_start);
            Button stopButton = activity.findViewById(R.id.btn_stop);
            Button sampleButton = activity.findViewById(R.id.btn_test_sample);
            boolean hasPunctuationOverride = BenchmarkConfigOverrides.hasPostProcessOverrides(arguments);
            String expectedPunctuationDisplay = BenchmarkConfigOverrides.readDisplayName(
                    arguments,
                    "VPCD (Quantized)"
            );

            Assert.assertEquals(1, asrSpinner.getAdapter().getCount());
            Assert.assertEquals(2, punctuationSpinner.getAdapter().getCount());
            Assert.assertTrue("expected bundled samples", sampleSpinner.getAdapter().getCount() > 0);
            Assert.assertEquals("Zipformer (CPU)", String.valueOf(asrSpinner.getSelectedItem()));
            if (!hasPunctuationOverride) {
                Assert.assertEquals(
                        "VPCD (Quantized)",
                        String.valueOf(punctuationSpinner.getSelectedItem())
                );
            }

            String laneSummary = text(activity, R.id.tv_runtime_lane);
            Assert.assertTrue(laneSummary, laneSummary.contains("CPU baseline"));
            Assert.assertTrue(laneSummary, laneSummary.contains("ASR=zipformer/fp32"));
            Assert.assertTrue(
                    laneSummary,
                    laneSummary.contains("Punc=" + expectedPunctuationDisplay)
            );
            Assert.assertTrue(laneSummary, laneSummary.contains("Mode=CPU_ONLY"));

            Assert.assertTrue(text(activity, R.id.tv_last_error), text(activity, R.id.tv_last_error).trim().isEmpty());
            Assert.assertEquals(View.GONE, liveControls.getVisibility());
            Assert.assertFalse("start button should not be shown", startButton.isShown());
            Assert.assertFalse("stop button should not be shown", stopButton.isShown());
            Assert.assertTrue("sample button should be enabled after init", sampleButton.isEnabled());
            sampleButton.performClick();
        });

        waitUntil("sample partial transcript", activity ->
                "RUNNING".equals(text(activity, R.id.tv_state))
                        && !text(activity, R.id.tv_realtime).trim().isEmpty()
        );

        waitUntil("sample inference completion", activity -> {
            String state = text(activity, R.id.tv_state);
            String finalText = text(activity, R.id.tv_final).trim();
            return "STOPPED".equals(state) && !finalText.isEmpty();
        });

        scenario.onActivity(activity -> {
            String rawText = text(activity, R.id.tv_raw_output).trim();
            String finalText = text(activity, R.id.tv_final).trim();
            String lastError = text(activity, R.id.tv_last_error).trim();
            StreamingPerfSnapshot snapshot = StreamingPerfTracker.getLatestSnapshot();

            Assert.assertFalse(rawText, rawText.isEmpty());
            Assert.assertFalse(rawText, rawText.startsWith("Decode error:"));
            Assert.assertFalse(finalText, finalText.startsWith("Model not ready"));
            Assert.assertFalse(finalText, finalText.startsWith("Decode error:"));
            Assert.assertFalse(finalText, finalText.isEmpty());
            Assert.assertTrue(lastError, lastError.isEmpty());
            Assert.assertNotNull("expected perf snapshot to be published", snapshot);
            Assert.assertTrue("expected at least one meaningful partial", snapshot.meaningfulPartialCount > 0);
            Assert.assertFalse("expected recorded partial offsets", snapshot.partialEventOffsetsMs.isEmpty());
            Assert.assertTrue("expected non-negative ttfp", snapshot.getTtfpMs() >= 0L);
            Assert.assertTrue("expected final latency >= ttfp", snapshot.getFinalMs() >= snapshot.getTtfpMs());
            Assert.assertTrue("expected non-negative first partial decode metrics", snapshot.firstPartialTotalMs >= 0L);
            Assert.assertTrue("expected non-negative first partial decoder session runs", snapshot.firstPartialDecoderSessionRuns >= 0);
            Assert.assertTrue("expected non-negative first partial joiner session runs", snapshot.firstPartialJoinerSessionRuns >= 0);
            Assert.assertTrue("expected partial resume path to activate", snapshot.partialResumeCount > 0);
            Assert.assertEquals("expected no partial full-decode fallback", 0, snapshot.partialFullDecodeFallbackCount);
            Assert.assertTrue("expected non-negative partial backlog max", snapshot.partialDecodeBacklogMax >= 0);
            Assert.assertTrue("expected non-negative partial coalesced count", snapshot.partialDecodeCoalescedCount >= 0);
            Assert.assertTrue("expected non-negative audio chunk copy total", snapshot.audioChunkCopyMsTotal >= 0.0d);
            Assert.assertTrue("expected non-negative feature extract total", snapshot.featureExtractMsTotal >= 0.0d);
            Assert.assertTrue("expected feature extract calls", snapshot.featureExtractCallCount > 0);
            Assert.assertTrue("expected raw final visibility metric", snapshot.rawFinalVisibleMs > 0L);
            Assert.assertTrue("expected raw final total metric", snapshot.rawFinalTotalMs > 0L);
            Assert.assertTrue("expected sample duration metric", snapshot.sampleDurationMs > 0L);
            Assert.assertTrue("expected raw final to wait for sample audio", snapshot.rawFinalVisibleMs >= snapshot.sampleDurationMs);
            Assert.assertTrue("expected non-negative raw lag after audio", snapshot.rawFinalLagAfterAudioMs >= 0L);
            Assert.assertTrue("expected punctuation to start after raw final", snapshot.punctuationStartedMs >= snapshot.rawFinalVisibleMs);
            if (snapshot.punctuatedFinalVisibleMs >= 0L) {
                Assert.assertTrue("expected punctuated final visibility metric", snapshot.punctuatedFinalVisibleMs >= snapshot.rawFinalVisibleMs);
                Assert.assertTrue("expected non-negative punctuated lag after audio", snapshot.punctuatedFinalLagAfterAudioMs >= 0L);
            }
            Assert.assertTrue(
                    "expected at least one final promotion outcome",
                    snapshot.finalPromotionChangedTextCount + snapshot.finalPromotionNoopCount > 0
            );
            Assert.assertEquals("expected no dropped frames in sample smoke", 0, snapshot.droppedFrameCount);
        });
    }

    private void waitUntil(String description, ActivityCondition condition) {
        long deadline = SystemClock.elapsedRealtime() + DEFAULT_TIMEOUT_MS;
        while (SystemClock.elapsedRealtime() < deadline) {
            final boolean[] matched = {false};
            scenario.onActivity(activity -> matched[0] = condition.matches(activity));
            if (matched[0]) {
                return;
            }
            SystemClock.sleep(250L);
        }

        Assert.fail("Timed out waiting for " + description + ". Last UI snapshot: " + snapshot());
    }

    private String snapshot() {
        final String[] snapshot = {""};
        scenario.onActivity(activity -> snapshot[0] =
                "state=" + text(activity, R.id.tv_state)
                        + ", lane=" + text(activity, R.id.tv_runtime_lane)
                        + ", realtime=" + text(activity, R.id.tv_realtime)
                        + ", raw=" + text(activity, R.id.tv_raw_output)
                        + ", final=" + text(activity, R.id.tv_final)
                        + ", error=" + text(activity, R.id.tv_last_error)
        );
        return snapshot[0];
    }

    private static String text(MainActivity activity, int viewId) {
        TextView textView = activity.findViewById(viewId);
        CharSequence value = textView == null ? null : textView.getText();
        return value == null ? "" : value.toString();
    }

    private static Intent buildLaunchIntent(Bundle arguments) {
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(), MainActivity.class);
        if (arguments != null && !arguments.isEmpty()) {
            intent.putExtras(new Bundle(arguments));
        }
        return intent;
    }

    private interface ActivityCondition {
        boolean matches(MainActivity activity);
    }
}
