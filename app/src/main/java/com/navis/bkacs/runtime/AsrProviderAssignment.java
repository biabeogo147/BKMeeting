package com.navis.bkacs.runtime;

import com.navis.bkacs.modelartifact.ModelArtifactComponent;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;

/** Provider placement derived only from manifest-v2 component truth. */
public final class AsrProviderAssignment {
    public final ExecutionMode requestedMode;
    public final RuntimeProvider encoderProvider;
    public final RuntimeProvider decoderProvider;
    public final RuntimeProvider joinerProvider;
    public final boolean strictQnn;

    private AsrProviderAssignment(
            ExecutionMode requestedMode,
            RuntimeProvider encoderProvider,
            RuntimeProvider decoderProvider,
            RuntimeProvider joinerProvider,
            boolean strictQnn
    ) {
        this.requestedMode = requestedMode == null
                ? ExecutionMode.CPU_ONLY
                : requestedMode;
        this.encoderProvider = encoderProvider == null
                ? RuntimeProvider.CPU
                : encoderProvider;
        this.decoderProvider = decoderProvider == null
                ? RuntimeProvider.CPU
                : decoderProvider;
        this.joinerProvider = joinerProvider == null
                ? RuntimeProvider.CPU
                : joinerProvider;
        this.strictQnn = strictQnn;
    }

    /**
     * Resolves provider placement from execution targets declared by the manifest.
     *
     * @param manifest canonical Zipformer manifest
     * @param runtimeConfig active runtime configuration
     * @return provider placement for encoder, decoder, and joiner
     */
    public static AsrProviderAssignment resolve(
            ModelArtifactManifest manifest,
            RuntimeConfig runtimeConfig
    ) {
        if (manifest == null) {
            throw new IllegalArgumentException("ASR artifact manifest is missing");
        }
        RuntimeConfig config = runtimeConfig == null
                ? new RuntimeConfig()
                : runtimeConfig;
        RuntimeProvider encoder = providerFor(
                config.executionMode,
                manifest.requireComponent("encoder")
        );
        RuntimeProvider decoder = providerFor(
                config.executionMode,
                manifest.requireComponent("decoder")
        );
        RuntimeProvider joiner = providerFor(
                config.executionMode,
                manifest.requireComponent("joiner")
        );
        boolean requestsQnn = encoder.isQnn() || decoder.isQnn() || joiner.isQnn();
        if (config.executionMode == ExecutionMode.QNN_HTP_STRICT && !requestsQnn) {
            throw new IllegalStateException(
                    "Strict QNN runtime requires a qnn-htp ASR component"
            );
        }
        return new AsrProviderAssignment(
                config.executionMode,
                encoder,
                decoder,
                joiner,
                requestsQnn && config.executionMode != ExecutionMode.QNN_CPU_TEST
        );
    }

    /**
     * Reports whether any ASR session uses a QNN execution provider.
     *
     * @return true when at least one component requests QNN
     */
    public boolean requestsQnn() {
        return encoderProvider.isQnn()
                || decoderProvider.isQnn()
                || joinerProvider.isQnn();
    }

    private static RuntimeProvider providerFor(
            ExecutionMode mode,
            ModelArtifactComponent component
    ) {
        if (mode == null
                || mode == ExecutionMode.CPU_ONLY
                || !"qnn-htp".equals(component.executionTarget)) {
            return RuntimeProvider.CPU;
        }
        return mode == ExecutionMode.QNN_CPU_TEST
                ? RuntimeProvider.QNN_CPU
                : RuntimeProvider.QNN_HTP;
    }
}
