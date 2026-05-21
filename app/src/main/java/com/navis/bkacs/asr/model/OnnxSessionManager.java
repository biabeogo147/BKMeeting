package com.navis.bkacs.asr.model;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.storage.ModelPathResolver;
import com.navis.bkacs.runtime.AsrProviderAssignment;
import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.OrtSessionOptionsFactory;
import com.navis.bkacs.runtime.RuntimeConfig;
import com.navis.bkacs.runtime.RuntimeDiagnostics;
import com.navis.bkacs.runtime.QnnHtpRuntimeEnvironment;

public class OnnxSessionManager {
    private OrtEnvironment environment;
    private OrtSession encoderSession;
    private OrtSession decoderSession;
    private OrtSession joinerSession;
    private final OrtSessionOptionsFactory sessionOptionsFactory;
    private RuntimeDiagnostics diagnostics = RuntimeDiagnostics.builder("asr").build();

    public OnnxSessionManager() {
        this(new OrtSessionOptionsFactory());
    }

    OnnxSessionManager(OrtSessionOptionsFactory sessionOptionsFactory) {
        this.sessionOptionsFactory = sessionOptionsFactory == null
                ? new OrtSessionOptionsFactory()
                : sessionOptionsFactory;
    }

    public synchronized void load(ModelPathResolver.ResolvedModelPaths paths, AsrConfig.InferenceConfig config) throws OrtException {
        load(paths, config, null, new RuntimeConfig());
    }

    public synchronized void load(
            ModelPathResolver.ResolvedModelPaths paths,
            AsrConfig.InferenceConfig config,
            AsrConfig.ModelConfig modelConfig,
            RuntimeConfig runtimeConfig
    ) throws OrtException {
        if (encoderSession != null && decoderSession != null && joinerSession != null) {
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
        String modelName = modelConfig == null ? null : modelConfig.modelName;
        AsrProviderAssignment assignment = AsrProviderAssignment.resolve(
                modelName,
                paths == null ? null : paths.bundleManifest,
                activeRuntime
        );

        try {
            if (shouldProbeAutoQnn(activeRuntime, assignment)) {
                createSessions(paths, config, activeRuntime, assignment.forStrictProbe());
                closeSessionsOnly();
            }
            createSessions(paths, config, activeRuntime, assignment);
            diagnostics = RuntimeDiagnostics.builder("asr")
                    .requestedMode(activeRuntime.executionMode)
                    .selectedMode(assignment.requestsQnn() ? activeRuntime.executionMode : ExecutionMode.CPU_ONLY)
                    .modelName(modelName)
                    .asrProviders(assignment.encoderProvider, assignment.decoderProvider, assignment.joinerProvider)
                    .build();
        } catch (Throwable error) {
            closeSessionsOnly();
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

            AsrProviderAssignment fallback = AsrProviderAssignment.cpuOnly(activeRuntime.executionMode, modelName);
            createSessions(paths, config, new RuntimeConfig(), fallback);
            diagnostics = RuntimeDiagnostics.builder("asr")
                    .requestedMode(activeRuntime.executionMode)
                    .selectedMode(ExecutionMode.CPU_ONLY)
                    .modelName(modelName)
                    .asrProviders(fallback.encoderProvider, fallback.decoderProvider, fallback.joinerProvider)
                    .fallbackReason(error.getClass().getSimpleName() + ": " + error.getMessage())
                    .build();
        }
    }

    private static boolean shouldProbeAutoQnn(RuntimeConfig runtimeConfig, AsrProviderAssignment assignment) {
        return runtimeConfig.executionMode == ExecutionMode.AUTO_QNN_HTP_THEN_CPU
                && assignment.requestsQnn()
                && !assignment.strictQnn;
    }

    private void createSessions(
            ModelPathResolver.ResolvedModelPaths paths,
            AsrConfig.InferenceConfig config,
            RuntimeConfig runtimeConfig,
            AsrProviderAssignment assignment
    ) throws OrtException {
        if (paths == null) {
            throw new IllegalArgumentException("ASR model paths are missing");
        }
        AsrConfig.InferenceConfig inferenceConfig = config == null ? new AsrConfig.InferenceConfig() : config;
        encoderSession = environment.createSession(
                paths.encoderPath,
                sessionOptionsFactory.createRaw(
                        assignment.encoderProvider,
                        assignment.strictQnn,
                        runtimeConfig,
                        inferenceConfig
                )
        );
        decoderSession = environment.createSession(
                paths.decoderPath,
                sessionOptionsFactory.createRaw(
                        assignment.decoderProvider,
                        assignment.strictQnn,
                        runtimeConfig,
                        inferenceConfig
                )
        );
        joinerSession = environment.createSession(
                paths.joinerPath,
                sessionOptionsFactory.createRaw(
                        assignment.joinerProvider,
                        assignment.strictQnn,
                        runtimeConfig,
                        inferenceConfig
                )
        );
    }

    public synchronized OrtSession getEncoderSession() {
        if (encoderSession == null) {
            throw new IllegalStateException("ONNX session is not loaded");
        }
        return encoderSession;
    }

    public synchronized OrtSession getDecoderSession() {
        if (decoderSession == null) {
            throw new IllegalStateException("ONNX session is not loaded");
        }
        return decoderSession;
    }

    public synchronized OrtSession getJoinerSession() {
        if (joinerSession == null) {
            throw new IllegalStateException("ONNX session is not loaded");
        }
        return joinerSession;
    }

    public synchronized boolean isLoaded() {
        return encoderSession != null && decoderSession != null && joinerSession != null;
    }

    public synchronized RuntimeDiagnostics getDiagnostics() {
        return diagnostics;
    }

    public synchronized void close() {
        closeSessionsOnly();
        try {
            if (environment != null) {
                environment.close();
            }
        } catch (Exception ignored) {
        }
        environment = null;
    }

    private void closeSessionsOnly() {
        try {
            if (encoderSession != null) {
                encoderSession.close();
            }
        } catch (Exception ignored) {
        }
        encoderSession = null;

        try {
            if (decoderSession != null) {
                decoderSession.close();
            }
        } catch (Exception ignored) {
        }
        decoderSession = null;

        try {
            if (joinerSession != null) {
                joinerSession.close();
            }
        } catch (Exception ignored) {
        }
        joinerSession = null;
    }
}
