package com.navis.bkacs.postprocess.runtime;

import com.navis.bkacs.asr.model.DecodedTokensResult;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

public class PunctuationRuntime {
    private volatile PostProcessConfig config;
    private volatile PunctuationProcessor processor;

    public PunctuationRuntime(PostProcessConfig config) {
        updateConfig(config);
    }

    public String process(DecodedTokensResult decodedTokens) {
        PunctuationProcessor activeProcessor = processor;
        return activeProcessor == null ? "" : activeProcessor.process(decodedTokens);
    }

    public void updateModel(PostProcessConfig.ModelConfig modelConfig) {
        PostProcessConfig current = config == null ? new PostProcessConfig() : config;
        PostProcessConfig next = new PostProcessConfig(
                current.enabled,
                current.windowTokenCount,
                modelConfig == null ? current.model : modelConfig
        );
        updateConfig(next);
    }

    private void updateConfig(PostProcessConfig nextConfig) {
        config = nextConfig == null ? new PostProcessConfig() : nextConfig;
        processor = createProcessor(config);
    }

    private PunctuationProcessor createProcessor(PostProcessConfig nextConfig) {
        PostProcessConfig.ModelConfig modelConfig = nextConfig == null ? null : nextConfig.model;
        if (modelConfig != null && modelConfig.localPath != null && modelConfig.localPath.startsWith("assets://")) {
            return new AssetBackedPunctuationRuntime(modelConfig);
        }
        return new PassthroughPunctuationProcessor();
    }
}
