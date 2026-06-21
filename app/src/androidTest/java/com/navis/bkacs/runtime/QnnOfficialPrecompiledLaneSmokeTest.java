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

import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class QnnOfficialPrecompiledLaneSmokeTest {
    private static final long DEFAULT_TIMEOUT_MS = 240_000L;

    private ActivityScenario<MainActivity> scenario;

    @After
    public void tearDown() {
        if (scenario != null) {
            scenario.close();
        }
    }

    @Test
    public void qnnOfficialBuild_autoDetectsPrecompiledLane_andRunsSample() {
        Assume.assumeTrue(
                "Requires qnnOfficialArm64 surface with official QNN runtime packaging.",
                QnnInstrumentationTestSupport.isOfficialQnnPackagedSurface()
        );

        Assume.assumeTrue(
                "Set qnn.htp.required=true to run smoke validation on a Snapdragon device.",
                QnnInstrumentationTestSupport.requireQnnHtp()
        );

        QnnInstrumentationTestSupport.prepareDeviceForForegroundLaunch();
        Bundle arguments = InstrumentationRegistry.getArguments();
        boolean hasPunctuationOverride = BenchmarkConfigOverrides.hasPostProcessOverrides(arguments);
        String expectedPunctuationDisplay = BenchmarkConfigOverrides.readDisplayName(
                arguments,
                "VPCD (Quantized)"
        );
        scenario = ActivityScenario.launch(buildLaunchIntent(arguments));
        if (hasPunctuationOverride) {
            scenario.onActivity(activity -> activity.applyBenchmarkOverrides(arguments));
        }

        waitUntil("engine initialization", activity ->
                "INITIALIZED".equals(text(activity, R.id.tv_state))
                        && (!hasPunctuationOverride
                        || text(activity, R.id.tv_runtime_lane).contains("Punc=" + expectedPunctuationDisplay))
        );

        scenario.onActivity(activity -> {
            Spinner asrSpinner = activity.findViewById(R.id.spinner_model);
            Spinner punctuationSpinner = activity.findViewById(R.id.spinner_punctuation_model);
            Spinner sampleSpinner = activity.findViewById(R.id.spinner_sample);
            View liveControls = activity.findViewById(R.id.layout_live_controls);
            Button startButton = activity.findViewById(R.id.btn_start);
            Button stopButton = activity.findViewById(R.id.btn_stop);
            Button sampleButton = activity.findViewById(R.id.btn_test_sample);

            Assert.assertEquals(2, asrSpinner.getAdapter().getCount());
            Assert.assertEquals(2, punctuationSpinner.getAdapter().getCount());
            Assert.assertTrue("expected bundled samples", sampleSpinner.getAdapter().getCount() > 0);
            Assert.assertEquals("Zipformer (NPU)", String.valueOf(asrSpinner.getSelectedItem()));
            if (!hasPunctuationOverride) {
                Assert.assertEquals(
                        "VPCD (Quantized)",
                        String.valueOf(punctuationSpinner.getSelectedItem())
                );
            }

            String laneSummary = text(activity, R.id.tv_runtime_lane);
            Assert.assertTrue(laneSummary, laneSummary.contains("AI Hub precompiled ASR lane + CPU punctuation"));
            Assert.assertTrue(laneSummary, laneSummary.contains("ASR=zipformer/precompiled_qnn_onnx"));
            Assert.assertTrue(
                    laneSummary,
                    laneSummary.contains("Punc=" + expectedPunctuationDisplay)
            );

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

            Assert.assertFalse(rawText, rawText.isEmpty());
            Assert.assertFalse(rawText, rawText.startsWith("Decode error:"));
            Assert.assertFalse(finalText, finalText.startsWith("Model not ready"));
            Assert.assertFalse(finalText, finalText.startsWith("Decode error:"));
            Assert.assertFalse(finalText, finalText.isEmpty());
            Assert.assertTrue(lastError, lastError.isEmpty());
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
                        + ", tokens=" + text(activity, R.id.tv_tokens)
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
