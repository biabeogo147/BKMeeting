package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

import java.util.List;

public class PunctuationRuntime {
    private final BpeTokenizer tokenizer;
    private volatile RecognizerConfig.PostProcessConfig config;
    private volatile PunctuationProcessor processor;

    public PunctuationRuntime(RecognizerConfig.PostProcessConfig config, BpeTokenizer tokenizer) {
        this.tokenizer = tokenizer;
        updateConfig(config);
    }

    public String processTokens(List<Integer> tokenIds) {
        PunctuationProcessor activeProcessor = processor;
        return activeProcessor == null ? "" : activeProcessor.processTokens(tokenIds);
    }

    public void updateModel(RecognizerConfig.PostProcessConfig.ModelConfig modelConfig) {
        RecognizerConfig.PostProcessConfig current = config == null ? new RecognizerConfig.PostProcessConfig() : config;
        RecognizerConfig.PostProcessConfig next = new RecognizerConfig.PostProcessConfig(
                current.enabled,
                current.windowTokenCount,
                modelConfig == null ? current.model : modelConfig
        );
        updateConfig(next);
    }

    private void updateConfig(RecognizerConfig.PostProcessConfig nextConfig) {
        config = nextConfig == null ? new RecognizerConfig.PostProcessConfig() : nextConfig;
        processor = createProcessor(config);
    }

    private PunctuationProcessor createProcessor(RecognizerConfig.PostProcessConfig nextConfig) {
        if (tokenizer == null) {
            return null;
        }
        RecognizerConfig.PostProcessConfig.ModelConfig modelConfig = nextConfig == null ? null : nextConfig.model;
        if (modelConfig != null && modelConfig.localPath != null && modelConfig.localPath.startsWith("assets://")) {
            return new AssetBackedPunctuationRuntime(modelConfig, tokenizer);
        }
        return new PassthroughPunctuationProcessor(tokenizer);
    }
}
