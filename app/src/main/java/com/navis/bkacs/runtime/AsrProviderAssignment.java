package com.navis.bkacs.runtime;

import com.navis.bkacs.modelbundle.ModelBundleManifest;

public final class AsrProviderAssignment {
    public final ExecutionMode requestedMode;
    public final String modelName;
    public final RuntimeProvider encoderProvider;
    public final RuntimeProvider decoderProvider;
    public final RuntimeProvider joinerProvider;
    public final boolean strictQnn;

    private AsrProviderAssignment(
            ExecutionMode requestedMode,
            String modelName,
            RuntimeProvider encoderProvider,
            RuntimeProvider decoderProvider,
            RuntimeProvider joinerProvider,
            boolean strictQnn
    ) {
        this.requestedMode = requestedMode == null ? ExecutionMode.CPU_ONLY : requestedMode;
        this.modelName = modelName;
        this.encoderProvider = encoderProvider == null ? RuntimeProvider.CPU : encoderProvider;
        this.decoderProvider = decoderProvider == null ? RuntimeProvider.CPU : decoderProvider;
        this.joinerProvider = joinerProvider == null ? RuntimeProvider.CPU : joinerProvider;
        this.strictQnn = strictQnn;
    }

    public static AsrProviderAssignment cpuOnly(ExecutionMode requestedMode, String modelName) {
        return new AsrProviderAssignment(
                requestedMode,
                modelName,
                RuntimeProvider.CPU,
                RuntimeProvider.CPU,
                RuntimeProvider.CPU,
                false
        );
    }

    public static AsrProviderAssignment resolve(
            String modelName,
            ModelBundleManifest manifest,
            RuntimeConfig runtimeConfig
    ) {
        RuntimeConfig config = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        ExecutionMode mode = config.executionMode;
        RuntimeProvider encoderProvider = providerForComponent(mode, ModelBundleQnnCapability.isZipformerEncoderQnnCandidate(manifest));
        RuntimeProvider decoderProvider = providerForComponent(mode, ModelBundleQnnCapability.isZipformerDecoderQnnCandidate(manifest));
        RuntimeProvider joinerProvider = providerForComponent(mode, ModelBundleQnnCapability.isZipformerJoinerQnnCandidate(manifest));
        boolean anyQnnCapable = encoderProvider.isQnn() || decoderProvider.isQnn() || joinerProvider.isQnn();
        if (!anyQnnCapable || mode == ExecutionMode.CPU_ONLY) {
            return cpuOnly(mode, modelName);
        }
        return new AsrProviderAssignment(
                mode,
                modelName,
                encoderProvider,
                decoderProvider,
                joinerProvider,
                mode == ExecutionMode.QNN_HTP_STRICT
        );
    }

    private static RuntimeProvider providerForComponent(ExecutionMode mode, boolean qnnCapable) {
        if (!qnnCapable || mode == null || mode == ExecutionMode.CPU_ONLY) {
            return RuntimeProvider.CPU;
        }
        if (mode == ExecutionMode.QNN_CPU_TEST) {
            return RuntimeProvider.QNN_CPU;
        }
        return RuntimeProvider.QNN_HTP;
    }

    public boolean requestsQnn() {
        return encoderProvider.isQnn() || decoderProvider.isQnn() || joinerProvider.isQnn();
    }

    public AsrProviderAssignment forStrictProbe() {
        if (!requestsQnn() || strictQnn) {
            return this;
        }
        return new AsrProviderAssignment(
                requestedMode,
                modelName,
                encoderProvider,
                decoderProvider,
                joinerProvider,
                true
        );
    }

}
