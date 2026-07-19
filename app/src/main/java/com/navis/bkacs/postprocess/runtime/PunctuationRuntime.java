package com.navis.bkacs.postprocess.runtime;

import android.content.Context;
import android.util.Log;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

public class PunctuationRuntime {
    private static final String TAG = "PunctuationRuntime";

    private final Context appContext;
    private final ProcessorFactory processorFactory;
    private volatile PostProcessConfig config;
    private volatile PunctuationProcessor processor;

    public PunctuationRuntime(Context context, PostProcessConfig config) {
        this(context, config, null);
    }

    PunctuationRuntime(Context context, PostProcessConfig config, ProcessorFactory processorFactory) {
        this.appContext = context == null ? null : context.getApplicationContext();
        this.processorFactory = processorFactory == null ? this::createDefaultProcessor : processorFactory;
        updateConfig(config);
    }

    public String process(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null) {
            return "";
        }
        PostProcessConfig activeConfig = config;
        if (activeConfig == null || !activeConfig.enabled) {
            return decodedTokens.rawText;
        }
        PunctuationProcessor activeProcessor = processor;
        return requireProcessor(activeProcessor).process(decodedTokens);
    }

    public String processWithStrategy(DecodedTokensResult decodedTokens, PostProcessConfig.StrategyConfig strategyConfig) {
        if (decodedTokens == null) {
            return "";
        }
        PostProcessConfig activeConfig = config;
        if (activeConfig == null || !activeConfig.enabled) {
            return decodedTokens.rawText;
        }
        PunctuationProcessor activeProcessor = processor;
        return requireProcessor(activeProcessor).processWithStrategy(
                decodedTokens,
                strategyConfig
        );
    }

    public String processFastPromoteCandidate(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null) {
            return "";
        }
        PostProcessConfig activeConfig = config;
        if (activeConfig == null || !activeConfig.enabled) {
            return decodedTokens.rawText;
        }
        PunctuationProcessor activeProcessor = processor;
        return requireProcessor(activeProcessor).processFastPromoteCandidate(decodedTokens);
    }

    public boolean requiresFastPromoteRefinement(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null) {
            return false;
        }
        PostProcessConfig activeConfig = config;
        if (activeConfig == null || !activeConfig.enabled) {
            return false;
        }
        PunctuationProcessor activeProcessor = processor;
        return requireProcessor(activeProcessor).requiresFastPromoteRefinement(decodedTokens);
    }

    public String processFullTranscript(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null) {
            return "";
        }
        PostProcessConfig activeConfig = config;
        if (activeConfig == null || !activeConfig.enabled) {
            return decodedTokens.rawText;
        }
        PunctuationProcessor activeProcessor = processor;
        return requireProcessor(activeProcessor).processFullTranscript(decodedTokens);
    }

    public void release() {
        releaseProcessor(processor);
        processor = null;
    }

    private void updateConfig(PostProcessConfig nextConfig) {
        releaseProcessor(processor);
        config = nextConfig == null ? new PostProcessConfig() : nextConfig;
        processor = config.enabled ? processorFactory.create(config) : null;
    }

    private PunctuationProcessor createDefaultProcessor(PostProcessConfig nextConfig) {
        PostProcessConfig.ModelConfig modelConfig = nextConfig == null ? null : nextConfig.model;
        if (appContext == null || modelConfig == null) {
            return null;
        }
        try {
            PunctuationProcessor punctuationProcessor = new PunctuationProcessor(appContext, nextConfig);
            Log.i(TAG, "PUNCT_RUNTIME " + punctuationProcessor.runtimeDiagnosticsLogLine());
            return punctuationProcessor;
        } catch (Throwable error) {
            throw new IllegalStateException(
                    "Cannot initialize canonical punctuation artifact for "
                            + modelConfig.modelFamily,
                    error
            );
        }
    }

    private static PunctuationProcessor requireProcessor(
            PunctuationProcessor punctuationProcessor
    ) {
        if (punctuationProcessor == null) {
            throw new IllegalStateException(
                    "Punctuation is enabled but its canonical artifact is unavailable"
            );
        }
        return punctuationProcessor;
    }

    private static void releaseProcessor(PunctuationProcessor punctuationProcessor) {
        if (punctuationProcessor == null) {
            return;
        }
        punctuationProcessor.release();
    }

    interface ProcessorFactory {
        PunctuationProcessor create(PostProcessConfig config);
    }
}
