package com.navis.bkacs.runtime;

import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtLoggingLevel;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.asr.api.AsrConfig;

public final class OrtSessionOptionsFactory {
    public static final String DISABLE_CPU_EP_FALLBACK = "session.disable_cpu_ep_fallback";

    private final OrtSessionOptionsConfigurer configurer;
    private final SessionOptionsCreator sessionOptionsCreator;

    public OrtSessionOptionsFactory() {
        this(
                new DefaultOrtSessionOptionsConfigurer(),
                OnnxOrtSessionOptionsAdapter::new
        );
    }

    public OrtSessionOptionsFactory(OrtSessionOptionsConfigurer configurer) {
        this(
                configurer,
                OnnxOrtSessionOptionsAdapter::new
        );
    }

    public OrtSessionOptionsFactory(OrtSessionOptionsConfigurer configurer, SessionOptionsCreator sessionOptionsCreator) {
        this.configurer = configurer == null ? new DefaultOrtSessionOptionsConfigurer() : configurer;
        this.sessionOptionsCreator = sessionOptionsCreator == null ? OnnxOrtSessionOptionsAdapter::new : sessionOptionsCreator;
    }

    public OrtSessionOptionsAdapter create(
            RuntimeProvider provider,
            boolean strictQnn,
            RuntimeConfig runtimeConfig,
            AsrConfig.InferenceConfig inferenceConfig
    ) throws OrtException {
        OrtSessionOptionsAdapter options = sessionOptionsCreator.create();
        RuntimeConfig activeRuntime = runtimeConfig == null ? new RuntimeConfig() : runtimeConfig;
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        AsrConfig.InferenceConfig threads = inferenceConfig == null
                ? new AsrConfig.InferenceConfig()
                : inferenceConfig;
        options.setIntraOpNumThreads(threads.intraOpThreads);
        options.setInterOpNumThreads(threads.interOpThreads);
        options.setSessionLogLevel(resolveLogLevel(activeRuntime.ortSessionLogLevel));
        options.setSessionLogVerbosityLevel(activeRuntime.ortSessionLogVerbosityLevel);
        if (strictQnn && provider != null && provider.isQnn()) {
            options.addConfigEntry(DISABLE_CPU_EP_FALLBACK, "1");
        }
        if (provider != null && provider.isQnn()) {
            configurer.addQnn(options, QnnProviderOptions.forProvider(provider, activeRuntime));
        }
        return options;
    }

    public OrtSession.SessionOptions createRaw(
            RuntimeProvider provider,
            boolean strictQnn,
            RuntimeConfig runtimeConfig,
            AsrConfig.InferenceConfig inferenceConfig
    ) throws OrtException {
        return create(provider, strictQnn, runtimeConfig, inferenceConfig).unwrap();
    }

    public OrtSessionOptionsAdapter createForPunctuation(
            RuntimeProvider provider,
            boolean strictQnn,
            RuntimeConfig runtimeConfig
    ) throws OrtException {
        return create(provider, strictQnn, runtimeConfig, new AsrConfig.InferenceConfig(true, 200, 80, 1, 1));
    }

    public OrtSession.SessionOptions createRawForPunctuation(
            RuntimeProvider provider,
            boolean strictQnn,
            RuntimeConfig runtimeConfig
    ) throws OrtException {
        return createForPunctuation(provider, strictQnn, runtimeConfig).unwrap();
    }

    public interface SessionOptionsCreator {
        OrtSessionOptionsAdapter create() throws OrtException;
    }

    private static OrtLoggingLevel resolveLogLevel(String level) {
        if (level == null) {
            return OrtLoggingLevel.ORT_LOGGING_LEVEL_WARNING;
        }
        switch (level.trim().toLowerCase()) {
            case "verbose":
                return OrtLoggingLevel.ORT_LOGGING_LEVEL_VERBOSE;
            case "info":
                return OrtLoggingLevel.ORT_LOGGING_LEVEL_INFO;
            case "error":
                return OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR;
            case "fatal":
                return OrtLoggingLevel.ORT_LOGGING_LEVEL_FATAL;
            case "warning":
            default:
                return OrtLoggingLevel.ORT_LOGGING_LEVEL_WARNING;
        }
    }
}
