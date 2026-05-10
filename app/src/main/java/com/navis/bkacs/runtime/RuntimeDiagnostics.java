package com.navis.bkacs.runtime;

public final class RuntimeDiagnostics {
    public final String domain;
    public final ExecutionMode requestedMode;
    public final ExecutionMode selectedMode;
    public final String modelName;
    public final RuntimeProvider encoderProvider;
    public final RuntimeProvider decoderProvider;
    public final RuntimeProvider joinerProvider;
    public final RuntimeProvider punctuationModelProvider;
    public final RuntimeProvider tokenizerProvider;
    public final String fallbackReason;

    private RuntimeDiagnostics(Builder builder) {
        this.domain = builder.domain;
        this.requestedMode = builder.requestedMode == null ? ExecutionMode.CPU_ONLY : builder.requestedMode;
        this.selectedMode = builder.selectedMode == null ? ExecutionMode.CPU_ONLY : builder.selectedMode;
        this.modelName = builder.modelName;
        this.encoderProvider = builder.encoderProvider;
        this.decoderProvider = builder.decoderProvider;
        this.joinerProvider = builder.joinerProvider;
        this.punctuationModelProvider = builder.punctuationModelProvider;
        this.tokenizerProvider = builder.tokenizerProvider;
        this.fallbackReason = builder.fallbackReason == null ? "" : builder.fallbackReason;
    }

    public String toLogLine() {
        return "domain=" + safe(domain)
                + " requested=" + requestedMode
                + " selected=" + selectedMode
                + " model=" + safe(modelName)
                + " encoder=" + safe(encoderProvider)
                + " decoder=" + safe(decoderProvider)
                + " joiner=" + safe(joinerProvider)
                + " punctuationModel=" + safe(punctuationModelProvider)
                + " tokenizer=" + safe(tokenizerProvider)
                + " fallbackReason=" + fallbackReason;
    }

    public static Builder builder(String domain) {
        return new Builder(domain);
    }

    private static String safe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    public static final class Builder {
        private final String domain;
        private ExecutionMode requestedMode;
        private ExecutionMode selectedMode;
        private String modelName;
        private RuntimeProvider encoderProvider;
        private RuntimeProvider decoderProvider;
        private RuntimeProvider joinerProvider;
        private RuntimeProvider punctuationModelProvider;
        private RuntimeProvider tokenizerProvider;
        private String fallbackReason;

        private Builder(String domain) {
            this.domain = domain;
        }

        public Builder requestedMode(ExecutionMode requestedMode) {
            this.requestedMode = requestedMode;
            return this;
        }

        public Builder selectedMode(ExecutionMode selectedMode) {
            this.selectedMode = selectedMode;
            return this;
        }

        public Builder modelName(String modelName) {
            this.modelName = modelName;
            return this;
        }

        public Builder asrProviders(RuntimeProvider encoderProvider, RuntimeProvider decoderProvider, RuntimeProvider joinerProvider) {
            this.encoderProvider = encoderProvider;
            this.decoderProvider = decoderProvider;
            this.joinerProvider = joinerProvider;
            return this;
        }

        public Builder punctuationProviders(RuntimeProvider modelProvider, RuntimeProvider tokenizerProvider) {
            this.punctuationModelProvider = modelProvider;
            this.tokenizerProvider = tokenizerProvider;
            return this;
        }

        public Builder fallbackReason(String fallbackReason) {
            this.fallbackReason = fallbackReason;
            return this;
        }

        public RuntimeDiagnostics build() {
            return new RuntimeDiagnostics(this);
        }
    }
}
