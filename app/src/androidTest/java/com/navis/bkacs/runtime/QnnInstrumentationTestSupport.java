package com.navis.bkacs.runtime;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.json.JSONObject;
import org.junit.Assert;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class QnnInstrumentationTestSupport {
    private static final String ARG_QNN_HTP_REQUIRED = "qnn.htp.required";
    private static final String ARG_AUTO_ALLOW_QNN = "qnn.auto.allowQnn";
    private static final String ARG_ORT_SESSION_LOG_LEVEL = "qnn.ort.sessionLogLevel";
    private static final String ARG_ORT_SESSION_LOG_VERBOSITY = "qnn.ort.sessionLogVerbosity";
    private static final String ARG_QNN_SOC_MODEL = "qnn.ort.socModel";
    private static final String ARG_QNN_HTP_ARCH = "qnn.ort.htpArch";
    private static final String ARG_QNN_DEVICE_ID = "qnn.ort.deviceId";
    private static final String ZIPFORMER_QNN_NAMESPACE = "models/asr/zipformer/qnn_u16u8";
    private static final String VPCD_QNN_NAMESPACE = "models/punctuation/vpcd/qnn_fixed_1024x128";
    private static final String ZIPFORMER_PRECOMPILED_NAMESPACE =
            "models/asr/zipformer/precompiled_qnn_onnx";
    private static final String VPCD_PRECOMPILED_NAMESPACE =
            "models/punctuation/vpcd/precompiled_qnn_onnx";

    private QnnInstrumentationTestSupport() {
    }

    public static Context appContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    public static void prepareDeviceForForegroundLaunch() {
        executeShellCommand("input keyevent 3");
        SystemClock.sleep(250L);
        executeShellCommand("input keyevent 82");
        SystemClock.sleep(250L);
        executeShellCommand("cmd statusbar collapse");
        SystemClock.sleep(250L);
    }

    public static boolean requireQnnHtp() {
        return booleanArg(ARG_QNN_HTP_REQUIRED, false);
    }

    public static boolean allowAutoQnnSuccess() {
        return booleanArg(ARG_AUTO_ALLOW_QNN, false);
    }

    public static RuntimeConfig autoQnnRuntime() {
        return new RuntimeConfig(
                ExecutionMode.AUTO_QNN_HTP_THEN_CPU,
                "htp",
                "balanced",
                false,
                sessionLogLevelArg(),
                sessionLogVerbosityArg(),
                intArg(ARG_QNN_SOC_MODEL, 0),
                intArg(ARG_QNN_HTP_ARCH, 0),
                intArg(ARG_QNN_DEVICE_ID, 0)
        );
    }

    public static RuntimeConfig strictQnnRuntime() {
        return new RuntimeConfig(
                ExecutionMode.QNN_HTP_STRICT,
                "htp",
                "balanced",
                false,
                sessionLogLevelArg(),
                sessionLogVerbosityArg(),
                intArg(ARG_QNN_SOC_MODEL, 0),
                intArg(ARG_QNN_HTP_ARCH, 0),
                intArg(ARG_QNN_DEVICE_ID, 0)
        );
    }

    public static AsrConfig.ModelConfig zipformerQnnModelConfig() {
        return new AsrConfig.ModelConfig(
                "zipformer/qnn_u16u8",
                ZIPFORMER_QNN_NAMESPACE,
                "bundle_manifest.json",
                ZIPFORMER_QNN_NAMESPACE
        );
    }

    public static AsrConfig.ModelConfig zipformerPrecompiledQnnModelConfig() {
        return new AsrConfig.ModelConfig(
                "zipformer/precompiled_qnn_onnx",
                ZIPFORMER_PRECOMPILED_NAMESPACE,
                "bundle_manifest.json",
                ZIPFORMER_PRECOMPILED_NAMESPACE
        );
    }

    public static PostProcessConfig.ModelConfig vpcdQnnModelConfig() {
        return new PostProcessConfig.ModelConfig(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                VPCD_QNN_NAMESPACE,
                "bundle_manifest.json",
                VPCD_QNN_NAMESPACE,
                false
        );
    }

    public static PostProcessConfig.ModelConfig vpcdPrecompiledQnnModelConfig() {
        return new PostProcessConfig.ModelConfig(
                "tourmii/vietnamese-punc-cap-denorm-v1",
                VPCD_PRECOMPILED_NAMESPACE,
                "bundle_manifest.json",
                VPCD_PRECOMPILED_NAMESPACE,
                false
        );
    }

    public static void assertAutoAsrDiagnostics(RuntimeDiagnostics diagnostics, ModelBundleManifest manifest) {
        Assert.assertNotNull(diagnostics);
        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, diagnostics.requestedMode);
        if (diagnostics.selectedMode == ExecutionMode.CPU_ONLY) {
            Assert.assertEquals(RuntimeProvider.CPU, diagnostics.encoderProvider);
            Assert.assertEquals(RuntimeProvider.CPU, diagnostics.decoderProvider);
            Assert.assertEquals(RuntimeProvider.CPU, diagnostics.joinerProvider);
            Assert.assertFalse("expected fallback reason for AUTO CPU fallback", diagnostics.fallbackReason.isEmpty());
            return;
        }

        Assert.assertTrue(
                "AUTO test saw QNN success without opt-in. Pass qnn.auto.allowQnn=true when validating on a QNN-capable target.",
                allowAutoQnnSuccess()
        );
        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, diagnostics.selectedMode);
        assertAsrProvidersMatchManifest(diagnostics, manifest, RuntimeProvider.QNN_HTP);
        Assert.assertTrue("unexpected fallback reason for QNN success: " + diagnostics.fallbackReason,
                diagnostics.fallbackReason.isEmpty());
    }

    public static void assertAutoPunctuationDiagnostics(RuntimeDiagnostics diagnostics) {
        Assert.assertNotNull(diagnostics);
        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, diagnostics.requestedMode);
        Assert.assertEquals(RuntimeProvider.CPU, diagnostics.tokenizerProvider);
        if (diagnostics.selectedMode == ExecutionMode.CPU_ONLY) {
            Assert.assertEquals(RuntimeProvider.CPU, diagnostics.punctuationModelProvider);
            Assert.assertFalse("expected fallback reason for AUTO CPU fallback", diagnostics.fallbackReason.isEmpty());
            return;
        }

        Assert.assertTrue(
                "AUTO punctuation test saw QNN success without opt-in. Pass qnn.auto.allowQnn=true when validating on a QNN-capable target.",
                allowAutoQnnSuccess()
        );
        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, diagnostics.selectedMode);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, diagnostics.punctuationModelProvider);
        Assert.assertTrue("unexpected fallback reason for QNN success: " + diagnostics.fallbackReason,
                diagnostics.fallbackReason.isEmpty());
    }

    public static void assertStrictAsrDiagnostics(RuntimeDiagnostics diagnostics, ModelBundleManifest manifest) {
        Assert.assertNotNull(diagnostics);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, diagnostics.requestedMode);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, diagnostics.selectedMode);
        assertAsrProvidersMatchManifest(diagnostics, manifest, RuntimeProvider.QNN_HTP);
        Assert.assertTrue("strict test should not report AUTO fallback: " + diagnostics.fallbackReason,
                diagnostics.fallbackReason.isEmpty());
    }

    private static void assertAsrProvidersMatchManifest(
            RuntimeDiagnostics diagnostics,
            ModelBundleManifest manifest,
            RuntimeProvider qnnProvider
    ) {
        Assert.assertEquals(expectedAsrProvider(manifest, "encoder", qnnProvider), diagnostics.encoderProvider);
        Assert.assertEquals(expectedAsrProvider(manifest, "decoder", qnnProvider), diagnostics.decoderProvider);
        Assert.assertEquals(expectedAsrProvider(manifest, "joiner", qnnProvider), diagnostics.joinerProvider);
    }

    private static RuntimeProvider expectedAsrProvider(
            ModelBundleManifest manifest,
            String component,
            RuntimeProvider qnnProvider
    ) {
        if ("encoder".equals(component) && ModelBundleQnnCapability.isZipformerEncoderQnnCandidate(manifest)) {
            return qnnProvider;
        }
        if ("decoder".equals(component) && ModelBundleQnnCapability.isZipformerDecoderQnnCandidate(manifest)) {
            return qnnProvider;
        }
        if ("joiner".equals(component) && ModelBundleQnnCapability.isZipformerJoinerQnnCandidate(manifest)) {
            return qnnProvider;
        }
        return RuntimeProvider.CPU;
    }

    public static void assertStrictPunctuationDiagnostics(RuntimeDiagnostics diagnostics) {
        Assert.assertNotNull(diagnostics);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, diagnostics.requestedMode);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, diagnostics.selectedMode);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, diagnostics.punctuationModelProvider);
        Assert.assertEquals(RuntimeProvider.CPU, diagnostics.tokenizerProvider);
        Assert.assertTrue("strict test should not report AUTO fallback: " + diagnostics.fallbackReason,
                diagnostics.fallbackReason.isEmpty());
    }

    public static void assertUsableTranscript(String rawText) {
        Assert.assertNotNull(rawText);
        Assert.assertFalse(rawText, rawText.startsWith("Decode error:"));
        Assert.assertFalse(normalizeDecodedText(rawText).isEmpty());
    }

    public static List<GoldenSample> readGoldenSamples(String assetPath) throws Exception {
        AssetManager assetManager = appContext().getAssets();
        List<GoldenSample> samples = new ArrayList<>();
        try (InputStream inputStream = assetManager.open(assetPath);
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

    public static String normalizeDecodedText(String rawText) {
        if (rawText == null) {
            return "";
        }
        return rawText
                .replace("â–", " ")
                .replace("Ã¢â€“Â", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    private static boolean booleanArg(String key, boolean defaultValue) {
        Bundle arguments = InstrumentationRegistry.getArguments();
        String raw = arguments == null ? null : arguments.getString(key);
        return raw == null ? defaultValue : Boolean.parseBoolean(raw);
    }

    private static String sessionLogLevelArg() {
        Bundle arguments = InstrumentationRegistry.getArguments();
        String raw = arguments == null ? null : arguments.getString(ARG_ORT_SESSION_LOG_LEVEL);
        return raw == null ? "warning" : raw.trim().toLowerCase();
    }

    private static int sessionLogVerbosityArg() {
        Bundle arguments = InstrumentationRegistry.getArguments();
        String raw = arguments == null ? null : arguments.getString(ARG_ORT_SESSION_LOG_VERBOSITY);
        if (raw == null || raw.trim().isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static int intArg(String key, int defaultValue) {
        Bundle arguments = InstrumentationRegistry.getArguments();
        String raw = arguments == null ? null : arguments.getString(key);
        if (raw == null || raw.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Math.max(0, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    private static void executeShellCommand(String command) {
        ParcelFileDescriptor descriptor = null;
        try {
            descriptor = InstrumentationRegistry.getInstrumentation()
                    .getUiAutomation()
                    .executeShellCommand(command);
        } catch (Exception ignored) {
            // Best-effort foreground prep for cloud devices; instrumentation still runs without it.
        } finally {
            if (descriptor != null) {
                try {
                    descriptor.close();
                } catch (Exception ignored) {
                    // no-op
                }
            }
        }
    }

    public static final class GoldenSample {
        public final String rawText;
        public final String expectedOutput;

        private GoldenSample(String rawText, String expectedOutput) {
            this.rawText = rawText;
            this.expectedOutput = expectedOutput;
        }
    }
}
