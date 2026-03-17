package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

public class AssetBackedPunctuationRuntime implements PunctuationProcessor {
    private final PostProcessConfig.ModelConfig modelConfig;
    private final PassthroughPunctuationProcessor passthroughProcessor;

    public AssetBackedPunctuationRuntime(PostProcessConfig.ModelConfig modelConfig) {
        this.modelConfig = modelConfig;
        this.passthroughProcessor = new PassthroughPunctuationProcessor();
    }

    @Override
    public String process(DecodedTokensResult decodedTokens) {
        // Placeholder only: asset-backed model is recognized but is not wired to inference yet.
        return passthroughProcessor.process(decodedTokens);
    }

    public String getModelPath() {
        return modelConfig == null ? null : modelConfig.localPath;
    }

    public boolean isAssetModel() {
        String path = getModelPath();
        return path != null && path.startsWith("assets://");
    }
}
