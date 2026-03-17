package com.navis.bkacs.postprocess.runtime;

import android.content.Context;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.postprocess.model.PunctuationInferenceEngine;
import com.navis.bkacs.postprocess.model.PunctuationOnnxSessionManager;
import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;
import com.navis.bkacs.postprocess.tokenizer.DictionaryPunctuationTokenizer;
import com.navis.bkacs.postprocess.tokenizer.PunctuationTokenizer;

public class AssetBackedPunctuationRuntime implements PunctuationProcessor {
    private final PostProcessConfig.ModelConfig modelConfig;
    private final PunctuationInferenceEngine inferenceEngine;
    private final PunctuationOnnxSessionManager sessionManager;
    private final PunctuationTokenizer tokenizer;
    private final PassthroughPunctuationProcessor passthroughProcessor = new PassthroughPunctuationProcessor();

    public AssetBackedPunctuationRuntime(Context context, PostProcessConfig config) throws Exception {
        this.modelConfig = config == null ? null : config.model;
        this.sessionManager = new PunctuationOnnxSessionManager();
        PunctuationModelPathResolver pathResolver = new PunctuationModelPathResolver(context, modelConfig);
        PunctuationModelPathResolver.ResolvedModelPaths paths = pathResolver.resolveModelPaths();
        sessionManager.load(paths);
        this.tokenizer = DictionaryPunctuationTokenizer.loadFromPaths(
                paths.dictionaryPath,
                paths.tokenizerConfigPath,
                paths.configPath,
                paths.generationConfigPath,
                paths.specialTokensMapPath
        );
        this.inferenceEngine = new PunctuationInferenceEngine(config, sessionManager, tokenizer);
    }

    @Override
    public String process(DecodedTokensResult decodedTokens) {
        if (inferenceEngine == null) {
            return passthroughProcessor.process(decodedTokens);
        }
        return inferenceEngine.process(decodedTokens);
    }

    @Override
    public void release() {
        sessionManager.close();
    }

    public String getModelName() {
        return modelConfig == null ? null : modelConfig.modelName;
    }
}
