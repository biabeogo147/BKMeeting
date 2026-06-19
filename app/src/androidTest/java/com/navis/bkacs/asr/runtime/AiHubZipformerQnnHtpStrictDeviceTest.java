package com.navis.bkacs.asr.runtime;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.audio.AudioFrame;
import com.navis.bkacs.asr.audio.SampleAudioFrameExtractor;
import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.asr.model.OnnxSessionManager;
import com.navis.bkacs.asr.model.StreamingInferenceEngine;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.runtime.QnnInstrumentationTestSupport;

import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

@RunWith(AndroidJUnit4.class)
public class AiHubZipformerQnnHtpStrictDeviceTest {
    private OnnxSessionManager sessionManager;

    @After
    public void tearDown() {
        if (sessionManager != null) {
            sessionManager.close();
        }
    }

    @Test
    public void strictQnnHtp_loadsPrecompiledZipformerLaneWithoutCpuFallback() throws Exception {
        Assume.assumeTrue(
                "Requires qnnOfficialArm64 surface with official QNN runtime packaging.",
                QnnInstrumentationTestSupport.isOfficialQnnPackagedSurface()
        );

        Assume.assumeTrue(
                "Set qnn.htp.required=true to run strict HTP validation on a Snapdragon device.",
                QnnInstrumentationTestSupport.requireQnnHtp()
        );

        Context appContext = QnnInstrumentationTestSupport.appContext();
        AsrConfig.InferenceConfig inferenceConfig = new AsrConfig.InferenceConfig();
        AsrConfig.ModelConfig modelConfig = QnnInstrumentationTestSupport.zipformerPrecompiledQnnModelConfig();
        ModelPathResolver.ResolvedModelPaths resolvedPaths =
                new ModelPathResolver(appContext, modelConfig).resolveModelPaths();

        sessionManager = new OnnxSessionManager();
        sessionManager.load(
                resolvedPaths,
                inferenceConfig,
                modelConfig,
                QnnInstrumentationTestSupport.strictQnnRuntime()
        );
        QnnInstrumentationTestSupport.assertStrictAsrDiagnostics(
                sessionManager.getDiagnostics(),
                resolvedPaths.bundleManifest
        );

        StreamingInferenceEngine inferenceEngine = new StreamingInferenceEngine(
                inferenceConfig,
                modelConfig,
                resolvedPaths,
                sessionManager.isLoaded(),
                sessionManager
        );

        List<AudioFrame> frames = SampleAudioFrameExtractor.extractFramesFromAsset(
                appContext,
                "speech/sample-1.mp3",
                resolvedPaths.bundleManifest == null
                        ? 16000
                        : resolvedPaths.bundleManifest.metadataInt("sample_rate", 16000),
                20
        );
        for (AudioFrame frame : frames) {
            inferenceEngine.acceptAudioChunk(frame);
        }

        DecodedTokensResult result = inferenceEngine.finalizeSegment();
        QnnInstrumentationTestSupport.assertUsableTranscript(result.rawText);
    }
}
