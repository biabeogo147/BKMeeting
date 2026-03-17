package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

import java.util.List;

public class AssetBackedPunctuationRuntime implements PunctuationProcessor {
    private final RecognizerConfig.PostProcessConfig.ModelConfig modelConfig;
    private final PassthroughPunctuationProcessor passthroughProcessor;

    public AssetBackedPunctuationRuntime(
            RecognizerConfig.PostProcessConfig.ModelConfig modelConfig,
            BpeTokenizer tokenizer
    ) {
        this.modelConfig = modelConfig;
        this.passthroughProcessor = new PassthroughPunctuationProcessor(tokenizer);
    }

    @Override
    public String processTokens(List<Integer> tokenIds) {
        // Placeholder only: asset-backed model is recognized but not wired to inference yet.
        return passthroughProcessor.processTokens(tokenIds);
    }

    public String getModelPath() {
        return modelConfig == null ? null : modelConfig.localPath;
    }

    public boolean isAssetModel() {
        String path = getModelPath();
        return path != null && path.startsWith("assets://");
    }
}
