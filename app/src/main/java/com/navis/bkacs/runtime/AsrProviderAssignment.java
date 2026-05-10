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
        boolean qnnCapable = isZipformerQnnModel(modelName) && ModelBundleQnnCapability.isQuantizedFixedShape(manifest);
        if (!qnnCapable || mode == ExecutionMode.CPU_ONLY) {
            return cpuOnly(mode, modelName);
        }
        if (mode == ExecutionMode.QNN_CPU_TEST) {
            return new AsrProviderAssignment(
                    mode,
                    modelName,
                    RuntimeProvider.QNN_CPU,
                    RuntimeProvider.CPU,
                    RuntimeProvider.CPU,
                    false
            );
        }
        return new AsrProviderAssignment(
                mode,
                modelName,
                RuntimeProvider.QNN_HTP,
                RuntimeProvider.CPU,
                RuntimeProvider.CPU,
                mode == ExecutionMode.QNN_HTP_STRICT
        );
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

    private static boolean isZipformerQnnModel(String modelName) {
        return modelName != null && modelName.contains("zipformer/qnn_u16u8");
    }
}
