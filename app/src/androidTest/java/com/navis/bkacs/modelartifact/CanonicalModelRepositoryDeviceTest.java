package com.navis.bkacs.modelartifact;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.navis.bkacs.BuildConfig;
import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.model.OnnxSessionManager;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.model.PunctuationOnnxSessionManager;
import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;
import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.QnnRuntimeSurfaceContract;
import com.navis.bkacs.runtime.RuntimeConfig;
import com.navis.bkacs.runtime.RuntimeProvider;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Physical-device checks for canonical model identity and strict HTP loading. */
@RunWith(AndroidJUnit4.class)
public final class CanonicalModelRepositoryDeviceTest {
    private static final String ZIPFORMER_COMPILED_CHECKSUM =
            "8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d";
    private static final String VPCD_COMPILED_CHECKSUM =
            "c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4";

    private OnnxSessionManager asrSession;
    private PunctuationOnnxSessionManager punctuationSession;

    /** Closes native sessions after each device assertion. */
    @After
    public void tearDown() {
        if (punctuationSession != null) {
            punctuationSession.close();
        }
        if (asrSession != null) {
            asrSession.close();
        }
    }

    /** Resolves exact retained NPU artifacts and loads both primary sessions on HTP. */
    @Test
    public void qnnSurfaceResolvesCanonicalArtifactsAndLoadsStrictHtp() throws Exception {
        Assume.assumeTrue(
                QnnRuntimeSurfaceContract.usesOfficialAndroidQnn(
                        BuildConfig.RUNTIME_SURFACE,
                        BuildConfig.QNN_RUNTIME_PACKAGED
                )
        );
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ModelArtifactRepository repository = new ModelArtifactRepository(context);
        ResolvedModelArtifact zipformer = repository.resolve(
                "zipformer",
                RuntimeTargetProfile.ARM64_QNN_PACKAGED
        );
        ResolvedModelArtifact vpcd = repository.resolve(
                "vpcd",
                RuntimeTargetProfile.ARM64_QNN_PACKAGED
        );

        Assert.assertEquals(
                ZIPFORMER_COMPILED_CHECKSUM,
                zipformer.manifest.requireComponent("encoder").checksum
        );
        Assert.assertEquals(
                VPCD_COMPILED_CHECKSUM,
                vpcd.manifest.requireComponent("model").checksum
        );
        Assert.assertEquals("qnn-htp", zipformer.manifest.requireComponent("encoder").executionTarget);
        Assert.assertEquals("cpu", zipformer.manifest.requireComponent("decoder").executionTarget);
        Assert.assertEquals("cpu", zipformer.manifest.requireComponent("joiner").executionTarget);
        Assert.assertEquals("qnn-htp", vpcd.manifest.requireComponent("model").executionTarget);
        Assert.assertEquals("cpu", vpcd.manifest.requireComponent("tokenizer_encode").executionTarget);
        Assert.assertEquals("cpu", vpcd.manifest.requireComponent("tokenizer_decode").executionTarget);

        RuntimeConfig strictHtp = new RuntimeConfig(
                ExecutionMode.QNN_HTP_STRICT,
                "htp",
                "balanced",
                false
        );
        AsrConfig.ModelConfig asrModel = new AsrConfig.ModelConfig("zipformer");
        ModelPathResolver.ResolvedModelPaths asrPaths =
                new ModelPathResolver(context, asrModel).resolveModelPaths();
        asrSession = new OnnxSessionManager();
        asrSession.load(asrPaths, new AsrConfig.InferenceConfig(), asrModel, strictHtp);
        Assert.assertEquals(RuntimeProvider.QNN_HTP, asrSession.getDiagnostics().encoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, asrSession.getDiagnostics().decoderProvider);
        Assert.assertEquals(RuntimeProvider.CPU, asrSession.getDiagnostics().joinerProvider);

        PostProcessConfig.ModelConfig punctuationModel =
                new PostProcessConfig.ModelConfig("vpcd");
        PunctuationModelPathResolver.ResolvedModelPaths punctuationPaths =
                new PunctuationModelPathResolver(context, punctuationModel).resolveModelPaths();
        punctuationSession = new PunctuationOnnxSessionManager();
        punctuationSession.load(punctuationPaths, punctuationModel, strictHtp);
        Assert.assertEquals(
                RuntimeProvider.QNN_HTP,
                punctuationSession.getDiagnostics().punctuationModelProvider
        );
        Assert.assertEquals(
                RuntimeProvider.CPU,
                punctuationSession.getDiagnostics().tokenizerProvider
        );
    }
}
