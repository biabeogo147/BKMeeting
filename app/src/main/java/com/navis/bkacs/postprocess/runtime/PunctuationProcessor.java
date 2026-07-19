package com.navis.bkacs.postprocess.runtime;

import android.content.Context;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.model.PunctuationInferenceEngine;
import com.navis.bkacs.postprocess.model.PunctuationOnnxSessionManager;
import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;
import com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizer;
import com.navis.bkacs.postprocess.tokenizer.OrtTokenizerSessionManager;

public class PunctuationProcessor {
    private final PunctuationInferenceEngine inferenceEngine;
    private final PunctuationOnnxSessionManager sessionManager;
    private final OrtTokenizerSessionManager tokenizerSessionManager;
    private final PostProcessConfig config;

    public PunctuationProcessor(Context context, PostProcessConfig config) throws Exception {
        this.config = config == null ? new PostProcessConfig() : config;
        this.sessionManager = new PunctuationOnnxSessionManager();
        this.tokenizerSessionManager = new OrtTokenizerSessionManager();

        PunctuationModelPathResolver pathResolver = new PunctuationModelPathResolver(
                context,
                this.config.model
        );
        PunctuationModelPathResolver.ResolvedModelPaths paths = pathResolver.resolveModelPaths();

        sessionManager.load(
                paths,
                this.config.model,
                this.config.runtime
        );
        tokenizerSessionManager.load(paths, sessionManager.getEnvironment());

        this.inferenceEngine = new PunctuationInferenceEngine(
                this.config,
                sessionManager,
                new OrtPunctuationTokenizer(
                        paths.artifactManifest,
                        tokenizerSessionManager,
                        paths.tokenizerToModelIdMapPath,
                        paths.modelToTokenizerIdMapPath
                )
        );
    }

    public String process(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null) {
            return "";
        }
        return inferenceEngine == null ? decodedTokens.rawText : inferenceEngine.process(decodedTokens);
    }

    public String processWithStrategy(DecodedTokensResult decodedTokens, PostProcessConfig.StrategyConfig strategyConfig) {
        if (decodedTokens == null) {
            return "";
        }
        return inferenceEngine == null ? decodedTokens.rawText : inferenceEngine.process(decodedTokens, strategyConfig);
    }

    public String processFastPromoteCandidate(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null) {
            return "";
        }
        return inferenceEngine == null ? decodedTokens.rawText : inferenceEngine.processFastPromoteCandidate(decodedTokens);
    }

    public boolean requiresFastPromoteRefinement(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null || inferenceEngine == null) {
            return false;
        }
        return inferenceEngine.requiresFastPromoteRefinement(decodedTokens);
    }

    public String processFullTranscript(DecodedTokensResult decodedTokens) {
        if (decodedTokens == null) {
            return "";
        }
        PostProcessConfig.StrategyConfig baseStrategy =
                config == null || config.strategy == null
                        ? PostProcessConfig.StrategyConfig.defaultsForWindow(24)
                        : config.strategy;
        PostProcessConfig.StrategyConfig fullTranscriptStrategy = new PostProcessConfig.StrategyConfig(
                PostProcessConfig.StrategyConfig.Mode.FULL_TRANSCRIPT,
                baseStrategy.tailWindowTokenCount,
                baseStrategy.chunkTokenCount,
                baseStrategy.chunkOverlapTokenCount,
                baseStrategy.fastPromoteTailTokenCount
        );
        return inferenceEngine == null
                ? decodedTokens.rawText
                : inferenceEngine.process(decodedTokens, fullTranscriptStrategy);
    }

    public void release() {
        if (tokenizerSessionManager != null) {
            tokenizerSessionManager.close();
        }
        if (sessionManager != null) {
            sessionManager.close();
        }
    }

    public String runtimeDiagnosticsLogLine() {
        return sessionManager == null ? "" : sessionManager.getDiagnostics().toLogLine();
    }
}
