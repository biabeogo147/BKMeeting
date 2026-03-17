package com.navis.bkacs.postprocess.api;

public class PostProcessConfig {
    public final boolean enabled;
    public final int windowTokenCount;
    public final ModelConfig model;

    public PostProcessConfig() {
        this(true, 24, new ModelConfig());
    }

    public PostProcessConfig(boolean enabled, int windowTokenCount, ModelConfig model) {
        this.enabled = enabled;
        this.windowTokenCount = windowTokenCount;
        this.model = model == null ? new ModelConfig() : model;
    }

    public static class ModelConfig {
        public final String modelName;
        public final String localPath;

        public ModelConfig() {
            this(
                    "dragonSwing/vibert-capu",
                    "assets://vibert-capu"
            );
        }

        public ModelConfig(String modelName, String localPath) {
            this.modelName = modelName;
            this.localPath = localPath;
        }
    }
}
