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
import com.navis.bkacs.asr.catalog.AsrModelCatalog;
import com.navis.bkacs.postprocess.catalog.PunctuationModelCatalog;

import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

@RunWith(AndroidJUnit4.class)
public class QnnOfficialPrecompiledLaneSmokeTest {
    private static final long DEFAULT_TIMEOUT_MS = 240_000L;
    private static final long CLEAR_STABILITY_MS = 1_500L;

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
                "VPCD (NPU)"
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
            Button clearButton = requireButton(activity, "btn_clear_output");

            Assert.assertEquals(2, asrSpinner.getAdapter().getCount());
            Assert.assertEquals(2, punctuationSpinner.getAdapter().getCount());
            Assert.assertTrue("expected bundled samples", sampleSpinner.getAdapter().getCount() > 0);
            Assert.assertEquals("Zipformer (CPU)", String.valueOf(asrSpinner.getSelectedItem()));
            if (!hasPunctuationOverride) {
                Assert.assertEquals("VPCD (NPU)", String.valueOf(punctuationSpinner.getSelectedItem()));
            }

            String laneSummary = text(activity, R.id.tv_runtime_lane);
            Assert.assertTrue(laneSummary, laneSummary.contains("AI Hub precompiled ASR lane + CPU punctuation"));
            Assert.assertTrue(laneSummary, laneSummary.contains("ASR=zipformer/precompiled_qnn_onnx"));
            Assert.assertTrue(laneSummary, laneSummary.contains("Punc=" + expectedPunctuationDisplay));

            Assert.assertTrue(text(activity, R.id.tv_last_error), text(activity, R.id.tv_last_error).trim().isEmpty());
            Assert.assertEquals(View.GONE, liveControls.getVisibility());
            Assert.assertFalse("start button should not be shown", startButton.isShown());
            Assert.assertFalse("stop button should not be shown", stopButton.isShown());
            Assert.assertTrue("sample button should be enabled after init", sampleButton.isEnabled());
            Assert.assertTrue("clear button should be enabled while idle", clearButton.isEnabled());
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

    @Test
    public void qnnOfficialBuild_canClearAndSwitchBetweenRuntimeTruthLanes() {
        Assume.assumeTrue(
                "Requires qnnOfficialArm64 surface with official QNN runtime packaging.",
                QnnInstrumentationTestSupport.isOfficialQnnPackagedSurface()
        );
        Assume.assumeTrue(
                "Set qnn.htp.required=true to run hosted Snapdragon validation.",
                QnnInstrumentationTestSupport.requireQnnHtp()
        );

        Bundle arguments = InstrumentationRegistry.getArguments();
        Assume.assumeFalse(
                "Demo lane-switch flow expects the live surface, not benchmark punctuation overrides.",
                BenchmarkConfigOverrides.hasPostProcessOverrides(arguments)
        );

        QnnInstrumentationTestSupport.prepareDeviceForForegroundLaunch();
        scenario = ActivityScenario.launch(buildLaunchIntent(arguments));

        waitUntil("engine initialization", activity ->
                "INITIALIZED".equals(text(activity, R.id.tv_state))
        );

        List<AsrModelCatalog.ModelOption> asrOptions = AsrModelCatalog.forTarget(RuntimeTargetProfile.ARM64_QNN_PACKAGED);
        List<PunctuationModelCatalog.ModelOption> punctuationOptions =
                PunctuationModelCatalog.forTarget(RuntimeTargetProfile.ARM64_QNN_PACKAGED);

        Assert.assertEquals("models/asr/zipformer/fp32", asrOptions.get(0).config.assetsBundleDir);
        Assert.assertEquals("models/asr/zipformer/precompiled_qnn_onnx", asrOptions.get(1).config.assetsBundleDir);
        Assert.assertEquals("models/punctuation/vpcd/vpcd_balanced", punctuationOptions.get(0).config.assetsBundleDir);
        Assert.assertEquals("models/punctuation/vpcd/fp32", punctuationOptions.get(1).config.assetsBundleDir);

        scenario.onActivity(activity -> {
            Spinner asrSpinner = activity.findViewById(R.id.spinner_model);
            Spinner punctuationSpinner = activity.findViewById(R.id.spinner_punctuation_model);
            Assert.assertEquals(2, asrSpinner.getAdapter().getCount());
            Assert.assertEquals(2, punctuationSpinner.getAdapter().getCount());
            asrSpinner.setSelection(0);
            punctuationSpinner.setSelection(1);
        });

        waitUntil("cpu truth pair selected on hosted device", activity ->
                "INITIALIZED".equals(text(activity, R.id.tv_state))
                        && ((Spinner) activity.findViewById(R.id.spinner_model)).getSelectedItemPosition() == 0
                        && ((Spinner) activity.findViewById(R.id.spinner_punctuation_model)).getSelectedItemPosition() == 1
                        && text(activity, R.id.tv_runtime_lane).contains("ASR=zipformer/fp32")
        );
        assertStable("idle before first sample remains empty", CLEAR_STABILITY_MS, activity ->
                "INITIALIZED".equals(text(activity, R.id.tv_state))
                        && text(activity, R.id.tv_realtime).trim().isEmpty()
                        && text(activity, R.id.tv_raw_output).trim().isEmpty()
                        && text(activity, R.id.tv_final).trim().isEmpty()
                        && "No token timestamps".equals(text(activity, R.id.tv_tokens))
        );

        scenario.onActivity(activity -> {
            Button sampleButton = activity.findViewById(R.id.btn_test_sample);
            sampleButton.performClick();
        });

        waitUntil("first pass partial transcript", activity ->
                "RUNNING".equals(text(activity, R.id.tv_state))
                        && !text(activity, R.id.tv_realtime).trim().isEmpty()
        );
        waitUntil("first pass completion", activity ->
                "STOPPED".equals(text(activity, R.id.tv_state))
                        && !text(activity, R.id.tv_final).trim().isEmpty()
        );

        scenario.onActivity(activity -> {
            Button clearButton = requireButton(activity, "btn_clear_output");
            clearButton.performClick();
        });

        waitUntil("clear output after first hosted run", activity ->
                "STOPPED".equals(text(activity, R.id.tv_state))
                        && text(activity, R.id.tv_realtime).trim().isEmpty()
                        && text(activity, R.id.tv_raw_output).trim().isEmpty()
                        && text(activity, R.id.tv_final).trim().isEmpty()
                        && "No token timestamps".equals(text(activity, R.id.tv_tokens))
        );
        assertStable("hosted clear output remains empty", CLEAR_STABILITY_MS, activity ->
                "STOPPED".equals(text(activity, R.id.tv_state))
                        && text(activity, R.id.tv_realtime).trim().isEmpty()
                        && text(activity, R.id.tv_raw_output).trim().isEmpty()
                        && text(activity, R.id.tv_final).trim().isEmpty()
                        && "No token timestamps".equals(text(activity, R.id.tv_tokens))
        );

        scenario.onActivity(activity -> {
            Spinner asrSpinner = activity.findViewById(R.id.spinner_model);
            Spinner punctuationSpinner = activity.findViewById(R.id.spinner_punctuation_model);
            asrSpinner.setSelection(1);
            punctuationSpinner.setSelection(0);
        });

        waitUntil("packaged truth pair selected after clear", activity ->
                "INITIALIZED".equals(text(activity, R.id.tv_state))
                        && ((Spinner) activity.findViewById(R.id.spinner_model)).getSelectedItemPosition() == 1
                        && ((Spinner) activity.findViewById(R.id.spinner_punctuation_model)).getSelectedItemPosition() == 0
                        && text(activity, R.id.tv_runtime_lane).contains("ASR=zipformer/precompiled_qnn_onnx")
        );
        assertStable("lane switch stays idle and empty before rerun", CLEAR_STABILITY_MS, activity ->
                "INITIALIZED".equals(text(activity, R.id.tv_state))
                        && text(activity, R.id.tv_realtime).trim().isEmpty()
                        && text(activity, R.id.tv_raw_output).trim().isEmpty()
                        && text(activity, R.id.tv_final).trim().isEmpty()
                        && "No token timestamps".equals(text(activity, R.id.tv_tokens))
        );

        scenario.onActivity(activity -> {
            Button sampleButton = activity.findViewById(R.id.btn_test_sample);
            Button clearButton = requireButton(activity, "btn_clear_output");
            Spinner asrSpinner = activity.findViewById(R.id.spinner_model);
            Spinner punctuationSpinner = activity.findViewById(R.id.spinner_punctuation_model);
            Spinner sampleSpinner = activity.findViewById(R.id.spinner_sample);

            Assert.assertTrue("sample button should be enabled before rerun", sampleButton.isEnabled());
            Assert.assertTrue("clear button should be enabled while idle", clearButton.isEnabled());
            Assert.assertTrue("asr spinner should be enabled while idle", asrSpinner.isEnabled());
            Assert.assertTrue("punctuation spinner should be enabled while idle", punctuationSpinner.isEnabled());
            Assert.assertTrue("sample spinner should be enabled while idle", sampleSpinner.isEnabled());

            sampleButton.performClick();
        });

        waitUntil("second pass partial transcript", activity ->
                "RUNNING".equals(text(activity, R.id.tv_state))
                        && !text(activity, R.id.tv_realtime).trim().isEmpty()
        );
        waitUntil("second pass completion", activity ->
                "STOPPED".equals(text(activity, R.id.tv_state))
                        && !text(activity, R.id.tv_final).trim().isEmpty()
        );

        scenario.onActivity(activity -> {
            String laneSummary = text(activity, R.id.tv_runtime_lane);
            String rawText = text(activity, R.id.tv_raw_output).trim();
            String finalText = text(activity, R.id.tv_final).trim();

            Assert.assertTrue(laneSummary, laneSummary.contains("AI Hub precompiled ASR lane + CPU punctuation"));
            Assert.assertTrue(laneSummary, laneSummary.contains("ASR=zipformer/precompiled_qnn_onnx"));
            Assert.assertFalse(rawText, rawText.isEmpty());
            Assert.assertFalse(finalText, finalText.isEmpty());
            Assert.assertFalse(rawText, rawText.startsWith("Decode error:"));
            Assert.assertFalse(finalText, finalText.startsWith("Decode error:"));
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

    private void assertStable(String description, long durationMs, ActivityCondition condition) {
        long deadline = SystemClock.elapsedRealtime() + durationMs;
        while (SystemClock.elapsedRealtime() < deadline) {
            final boolean[] matched = {false};
            scenario.onActivity(activity -> matched[0] = condition.matches(activity));
            if (!matched[0]) {
                Assert.fail("Stability check failed for " + description + ". Last UI snapshot: " + snapshot());
            }
            SystemClock.sleep(200L);
        }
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

    private static Button requireButton(MainActivity activity, String idName) {
        int viewId = activity.getResources().getIdentifier(idName, "id", activity.getPackageName());
        Assert.assertTrue("Missing view id for " + idName, viewId != 0);
        Button button = activity.findViewById(viewId);
        Assert.assertNotNull("Missing button for " + idName, button);
        return button;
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
