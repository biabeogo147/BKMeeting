package com.navis.bkacs.runtime;

import com.navis.bkacs.modelbundle.ModelBundleManifest;

public final class PunctuationProviderAssignment {
    public final ExecutionMode requestedMode;
    public final String modelName;
    public final RuntimeProvider modelProvider;
    public final RuntimeProvider tokenizerProvider;
    public final boolean strictQnn;

    private PunctuationProviderAssignment(
            ExecutionMode requestedMode,
            String modelName,
            RuntimeProvider modelProvider,
            RuntimeProvider tokenizerProvider,
            boolean strictQnn
    ) {
        this.requestedMode = requestedMode == null ? ExecutionMode.CPU_ONLY : requestedMode;
        this.modelName = modelName;
        this.modelProvider = modelProvider == null ? RuntimeProvider.CPU : modelProvider;
        this.tokenizerProvider = tokenizerProvider == null ? RuntimeProvider.CPU : tokenizerProvider;
        this.strictQnn = strictQnn;
    }

    public static PunctuationProviderAssignment cpuOnly(ExecutionMode requestedMode, String modelName) {
        return new PunctuationProviderAssignment(
                requestedMode,
                modelName,
                RuntimeProvider.CPU,
                RuntimeProvider.CPU,
                false
        );
    }

    public static PunctuationProviderAssignment resolve(
            String modelName,
            ModelBundleManifest manifest,
            RuntimeConfig runtimeConfig
    ) {
        RuntimeConfig config = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        ExecutionMode mode = config.executionMode;
        boolean qnnCapable = ModelBundleQnnCapability.isFixedShapeVpcdQnnCandidate(manifest);
        if (!qnnCapable || mode == ExecutionMode.CPU_ONLY) {
            return cpuOnly(mode, modelName);
        }
        if (mode == ExecutionMode.QNN_CPU_TEST) {
            return new PunctuationProviderAssignment(
                    mode,
                    modelName,
                    RuntimeProvider.QNN_CPU,
                    RuntimeProvider.CPU,
                    false
            );
        }
        return new PunctuationProviderAssignment(
                mode,
                modelName,
                RuntimeProvider.QNN_HTP,
                RuntimeProvider.CPU,
                mode == ExecutionMode.QNN_HTP_STRICT
        );
    }

    public boolean requestsQnn() {
        return modelProvider.isQnn();
    }

    public PunctuationProviderAssignment forStrictProbe() {
        if (!requestsQnn() || strictQnn) {
            return this;
        }
        return new PunctuationProviderAssignment(
                requestedMode,
                modelName,
                modelProvider,
                tokenizerProvider,
                true
        );
    }
}
