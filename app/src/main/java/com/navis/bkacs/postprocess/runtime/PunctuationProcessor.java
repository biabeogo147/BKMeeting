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

    public PunctuationProcessor(Context context, PostProcessConfig config) throws Exception {
        this.sessionManager = new PunctuationOnnxSessionManager();
        this.tokenizerSessionManager = new OrtTokenizerSessionManager();

        PunctuationModelPathResolver pathResolver = new PunctuationModelPathResolver(
                context,
                config == null ? null : config.model
        );
        PunctuationModelPathResolver.ResolvedModelPaths paths = pathResolver.resolveModelPaths();

        sessionManager.load(
                paths,
                config == null ? null : config.model,
                config == null ? null : config.runtime
        );
        tokenizerSessionManager.load(paths, sessionManager.getEnvironment());

        this.inferenceEngine = new PunctuationInferenceEngine(
                config,
                sessionManager,
                new OrtPunctuationTokenizer(
                        paths.bundleManifest,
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
