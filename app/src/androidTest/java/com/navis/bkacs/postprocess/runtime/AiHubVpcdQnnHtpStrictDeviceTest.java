package com.navis.bkacs.postprocess.runtime;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.model.PunctuationInferenceEngine;
import com.navis.bkacs.postprocess.model.PunctuationOnnxSessionManager;
import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;
import com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizer;
import com.navis.bkacs.postprocess.tokenizer.OrtTokenizerSessionManager;
import com.navis.bkacs.runtime.QnnInstrumentationTestSupport;

import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class AiHubVpcdQnnHtpStrictDeviceTest {
    private static final String GOLDEN_ASSET_PATH =
            "models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl";

    private PunctuationOnnxSessionManager sessionManager;
    private OrtTokenizerSessionManager tokenizerSessionManager;

    @After
    public void tearDown() {
        if (tokenizerSessionManager != null) {
            tokenizerSessionManager.close();
        }
        if (sessionManager != null) {
            sessionManager.close();
        }
    }

    @Test
    public void strictQnnHtp_loadsPrecompiledVpcdModelWithTokenizerOnCpu() throws Exception {
        Assume.assumeTrue(
                "Requires qnnOfficialArm64 surface with official QNN runtime packaging.",
                QnnInstrumentationTestSupport.isOfficialQnnPackagedSurface()
        );

        Assume.assumeTrue(
                "Set qnn.htp.required=true to run strict HTP validation on a Snapdragon device.",
                QnnInstrumentationTestSupport.requireQnnHtp()
        );

        Context appContext = QnnInstrumentationTestSupport.appContext();
        PostProcessConfig.ModelConfig modelConfig = QnnInstrumentationTestSupport.vpcdPrecompiledQnnModelConfig();
        PostProcessConfig config = new PostProcessConfig(
                true,
                24,
                modelConfig,
                QnnInstrumentationTestSupport.strictQnnRuntime()
        );

        PunctuationModelPathResolver.ResolvedModelPaths resolvedPaths =
                new PunctuationModelPathResolver(appContext, modelConfig).resolveModelPaths();
        sessionManager = new PunctuationOnnxSessionManager();
        tokenizerSessionManager = new OrtTokenizerSessionManager();

        sessionManager.load(resolvedPaths, modelConfig, config.runtime);
        QnnInstrumentationTestSupport.assertStrictPunctuationDiagnostics(sessionManager.getDiagnostics());

        tokenizerSessionManager.load(resolvedPaths, sessionManager.getEnvironment());
        PunctuationInferenceEngine inferenceEngine = new PunctuationInferenceEngine(
                config,
                sessionManager,
                new OrtPunctuationTokenizer(
                        resolvedPaths.bundleManifest,
                        tokenizerSessionManager,
                        resolvedPaths.tokenizerToModelIdMapPath,
                        resolvedPaths.modelToTokenizerIdMapPath
                )
        );

        List<QnnInstrumentationTestSupport.GoldenSample> samples =
                QnnInstrumentationTestSupport.readGoldenSamples(GOLDEN_ASSET_PATH);
        Assert.assertFalse("golden sample list must not be empty", samples.isEmpty());

        for (QnnInstrumentationTestSupport.GoldenSample sample : samples) {
            String actual = inferenceEngine.process(new DecodedTokensResult(
                    Collections.emptyList(),
                    sample.rawText,
                    Collections.emptyList()
            ));
            Assert.assertEquals(sample.rawText, sample.expectedOutput, actual);
        }
    }
}
