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
        public final String assetsModelDir;
        public final String modelFileName;
        public final String tokenizerFileName;
        public final String dictionaryFileName;
        public final String configFileName;
        public final String tokenizerConfigFileName;
        public final String specialTokensMapFileName;
        public final String generationConfigFileName;
        public final String localModelSubdir;
        public final boolean isRealtime;

        public ModelConfig() {
            this(
                    "tourmii/vietnamese-punc-cap-denorm-v1",
                    "vietnamese-punc-cap-denorm-v1",
                    "onnx/model.fp32.onnx",
                    "sentencepiece.bpe.model",
                    "dict.txt",
                    "config.json",
                    "tokenizer_config.json",
                    "special_tokens_map.json",
                    "generation_config.json",
                    "models/punctuation/vietnamese-punc-cap-denorm-v1",
                    false
            );
        }

        public ModelConfig(
                String modelName,
                String assetsModelDir,
                String modelFileName,
                String tokenizerFileName,
                String dictionaryFileName,
                String configFileName,
                String tokenizerConfigFileName,
                String specialTokensMapFileName,
                String generationConfigFileName,
                String localModelSubdir,
                boolean isRealtime
        ) {
            this.modelName = modelName;
            this.assetsModelDir = assetsModelDir;
            this.modelFileName = modelFileName;
            this.tokenizerFileName = tokenizerFileName;
            this.dictionaryFileName = dictionaryFileName;
            this.configFileName = configFileName;
            this.tokenizerConfigFileName = tokenizerConfigFileName;
            this.specialTokensMapFileName = specialTokensMapFileName;
            this.generationConfigFileName = generationConfigFileName;
            this.localModelSubdir = localModelSubdir;
            this.isRealtime = isRealtime;
        }

        public ModelConfig(
                String modelName,
                String assetsModelDir,
                String modelFileName,
                String tokenizerFileName,
                String configFileName,
                String localModelSubdir
        ) {
            this(
                    modelName,
                    assetsModelDir,
                    modelFileName,
                    tokenizerFileName,
                    "dict.txt",
                    configFileName,
                    "tokenizer_config.json",
                    "special_tokens_map.json",
                    "generation_config.json",
                    localModelSubdir,
                    false
            );
        }

        public ModelConfig(
                String modelName,
                String assetsModelDir,
                String modelFileName,
                String tokenizerFileName,
                String dictionaryFileName,
                String configFileName,
                String tokenizerConfigFileName,
                String specialTokensMapFileName,
                String generationConfigFileName,
                String localModelSubdir
        ) {
            this(
                    modelName,
                    assetsModelDir,
                    modelFileName,
                    tokenizerFileName,
                    dictionaryFileName,
                    configFileName,
                    tokenizerConfigFileName,
                    specialTokensMapFileName,
                    generationConfigFileName,
                    localModelSubdir,
                    false
            );
        }
    }
}
