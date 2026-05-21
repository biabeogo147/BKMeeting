package com.navis.bkacs.postprocess.model;

import android.util.Log;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;
import com.navis.bkacs.modelbundle.AiHubIoContract;
import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.OrtSessionOptionsFactory;
import com.navis.bkacs.runtime.PunctuationProviderAssignment;
import com.navis.bkacs.runtime.QnnHtpRuntimeEnvironment;
import com.navis.bkacs.runtime.RuntimeConfig;
import com.navis.bkacs.runtime.RuntimeDiagnostics;

public class PunctuationOnnxSessionManager {
    private static final String TAG = "PuncOnnxSession";
    private OrtEnvironment environment;
    private OrtSession session;
    private final OrtSessionOptionsFactory sessionOptionsFactory;
    private AiHubIoContract ioContract = AiHubIoContract.none();
    private RuntimeDiagnostics diagnostics = RuntimeDiagnostics.builder("punctuation").build();

    public PunctuationOnnxSessionManager() {
        this(new OrtSessionOptionsFactory());
    }

    PunctuationOnnxSessionManager(OrtSessionOptionsFactory sessionOptionsFactory) {
        this.sessionOptionsFactory = sessionOptionsFactory == null
                ? new OrtSessionOptionsFactory()
                : sessionOptionsFactory;
    }

    public synchronized void load(PunctuationModelPathResolver.ResolvedModelPaths paths) throws OrtException {
        load(paths, null, new RuntimeConfig());
    }

    public synchronized void load(
            PunctuationModelPathResolver.ResolvedModelPaths paths,
            PostProcessConfig.ModelConfig modelConfig,
            RuntimeConfig runtimeConfig
    ) throws OrtException {
        if (session != null) {
            return;
        }
        RuntimeConfig activeRuntime = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        try {
            QnnHtpRuntimeEnvironment.prepare(activeRuntime);
        } catch (java.io.IOException error) {
            throw new OrtException("Failed to prepare QNN HTP runtime: " + error.getMessage());
        }
        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }
        ioContract = paths == null ? AiHubIoContract.none() : paths.aiHubIoContract;
        String modelName = modelConfig == null ? null : modelConfig.modelName;
        PunctuationProviderAssignment assignment = PunctuationProviderAssignment.resolve(
                modelName,
                paths == null ? null : paths.bundleManifest,
                activeRuntime
        );
        try {
            if (shouldProbeAutoQnn(activeRuntime, assignment)) {
                session = createSession(paths, activeRuntime, assignment.forStrictProbe());
                closeSessionOnly();
            }
            session = createSession(paths, activeRuntime, assignment);
            diagnostics = RuntimeDiagnostics.builder("punctuation")
                    .requestedMode(activeRuntime.executionMode)
                    .selectedMode(assignment.requestsQnn() ? activeRuntime.executionMode : ExecutionMode.CPU_ONLY)
                    .modelName(modelName)
                    .punctuationProviders(assignment.modelProvider, assignment.tokenizerProvider)
                    .build();
        } catch (Throwable error) {
            closeSessionOnly();
            if (activeRuntime.executionMode != ExecutionMode.AUTO_QNN_HTP_THEN_CPU || !assignment.requestsQnn()) {
                if (error instanceof OrtException) {
                    throw (OrtException) error;
                }
                if (error instanceof RuntimeException) {
                    throw (RuntimeException) error;
                }
                if (error instanceof Error) {
                    throw (Error) error;
                }
                throw new RuntimeException(error);
            }

            PunctuationProviderAssignment fallback = PunctuationProviderAssignment.cpuOnly(activeRuntime.executionMode, modelName);
            session = createSession(paths, new RuntimeConfig(), fallback);
            diagnostics = RuntimeDiagnostics.builder("punctuation")
                    .requestedMode(activeRuntime.executionMode)
                    .selectedMode(ExecutionMode.CPU_ONLY)
                    .modelName(modelName)
                    .punctuationProviders(fallback.modelProvider, fallback.tokenizerProvider)
                    .fallbackReason(error.getClass().getSimpleName() + ": " + error.getMessage())
                    .build();
        }
        Log.i(TAG, "Loaded punctuation model: " + paths.modelPath);
        Log.i(TAG, "Punctuation inputs: " + session.getInputInfo().keySet());
        Log.i(TAG, "Punctuation outputs: " + session.getOutputInfo().keySet());
    }

    private static boolean shouldProbeAutoQnn(
            RuntimeConfig runtimeConfig,
            PunctuationProviderAssignment assignment
    ) {
        return runtimeConfig.executionMode == ExecutionMode.AUTO_QNN_HTP_THEN_CPU
                && assignment.requestsQnn()
                && !assignment.strictQnn;
    }

    private OrtSession createSession(
            PunctuationModelPathResolver.ResolvedModelPaths paths,
            RuntimeConfig runtimeConfig,
            PunctuationProviderAssignment assignment
    ) throws OrtException {
        if (paths == null) {
            throw new IllegalArgumentException("Punctuation model paths are missing");
        }
        return environment.createSession(
                paths.modelPath,
                sessionOptionsFactory.createRawForPunctuation(
                        assignment.modelProvider,
                        assignment.strictQnn,
                        runtimeConfig
                )
        );
    }

    public synchronized OrtSession getSession() {
        if (session == null) {
            throw new IllegalStateException("Punctuation ONNX session is not loaded");
        }
        return session;
    }

    public synchronized OrtEnvironment getEnvironment() {
        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }
        return environment;
    }

    public synchronized AiHubIoContract getIoContract() {
        return ioContract == null ? AiHubIoContract.none() : ioContract;
    }

    public synchronized RuntimeDiagnostics getDiagnostics() {
        return diagnostics;
    }

    public synchronized void close() {
        closeSessionOnly();
        try {
            if (environment != null) {
                environment.close();
            }
        } catch (Exception ignored) {
        }
        environment = null;
        ioContract = AiHubIoContract.none();
    }

    private void closeSessionOnly() {
        try {
            if (session != null) {
                session.close();
            }
        } catch (Exception ignored) {
        }
        session = null;
    }
}
