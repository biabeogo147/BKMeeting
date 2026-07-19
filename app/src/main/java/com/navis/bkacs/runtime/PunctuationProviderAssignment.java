package com.navis.bkacs.runtime;

import com.navis.bkacs.modelartifact.ModelArtifactComponent;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;

/** VPCD provider placement derived only from manifest-v2 component truth. */
public final class PunctuationProviderAssignment {
    public final ExecutionMode requestedMode;
    public final RuntimeProvider modelProvider;
    public final RuntimeProvider tokenizerProvider;
    public final boolean strictQnn;

    private PunctuationProviderAssignment(
            ExecutionMode requestedMode,
            RuntimeProvider modelProvider,
            RuntimeProvider tokenizerProvider,
            boolean strictQnn
    ) {
        this.requestedMode = requestedMode == null
                ? ExecutionMode.CPU_ONLY
                : requestedMode;
        this.modelProvider = modelProvider == null
                ? RuntimeProvider.CPU
                : modelProvider;
        this.tokenizerProvider = tokenizerProvider == null
                ? RuntimeProvider.CPU
                : tokenizerProvider;
        this.strictQnn = strictQnn;
    }

    /**
     * Resolves VPCD model placement while keeping tokenizer work on the CPU.
     *
     * @param manifest canonical VPCD manifest
     * @param runtimeConfig active runtime configuration
     * @return provider placement for model and tokenizer work
     */
    public static PunctuationProviderAssignment resolve(
            ModelArtifactManifest manifest,
            RuntimeConfig runtimeConfig
    ) {
        if (manifest == null) {
            throw new IllegalArgumentException("Punctuation artifact manifest is missing");
        }
        RuntimeConfig config = runtimeConfig == null
                ? new RuntimeConfig()
                : runtimeConfig;
        ModelArtifactComponent model = manifest.requireComponent("model");
        RuntimeProvider modelProvider;
        if (config.executionMode == ExecutionMode.CPU_ONLY
                || !"qnn-htp".equals(model.executionTarget)) {
            modelProvider = RuntimeProvider.CPU;
        } else if (config.executionMode == ExecutionMode.QNN_CPU_TEST) {
            modelProvider = RuntimeProvider.QNN_CPU;
        } else {
            modelProvider = RuntimeProvider.QNN_HTP;
        }
        if (config.executionMode == ExecutionMode.QNN_HTP_STRICT
                && !modelProvider.isQnn()) {
            throw new IllegalStateException(
                    "Strict QNN runtime requires a qnn-htp VPCD component"
            );
        }
        return new PunctuationProviderAssignment(
                config.executionMode,
                modelProvider,
                RuntimeProvider.CPU,
                modelProvider.isQnn()
                        && config.executionMode != ExecutionMode.QNN_CPU_TEST
        );
    }

    /**
     * Reports whether the VPCD model session uses QNN.
     *
     * @return true when the model component requests QNN
     */
    public boolean requestsQnn() {
        return modelProvider.isQnn();
    }
}
