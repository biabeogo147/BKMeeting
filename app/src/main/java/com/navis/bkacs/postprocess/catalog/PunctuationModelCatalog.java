package com.navis.bkacs.postprocess.catalog;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PunctuationModelCatalog {
    private PunctuationModelCatalog() {
    }

    public static List<ModelOption> all() {
        return Collections.unmodifiableList(Arrays.asList(
                new ModelOption(
                        "tourmii/vietnamese-punc-cap-denorm-v1 (int8)",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1-int8",
                                "vietnamese-punc-cap-denorm-v1",
                                "onnx/model.int8.onnx",
                                "sentencepiece.bpe.model",
                                "dict.txt",
                                "config.json",
                                "tokenizer_config.json",
                                "special_tokens_map.json",
                                "generation_config.json",
                                "models/punctuation/vietnamese-punc-cap-denorm-v1/int8"
                        )
                ),
                new ModelOption(
                        "tourmii/vietnamese-punc-cap-denorm-v1",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "vietnamese-punc-cap-denorm-v1",
                                "onnx/model.fp32.onnx",
                                "sentencepiece.bpe.model",
                                "dict.txt",
                                "config.json",
                                "tokenizer_config.json",
                                "special_tokens_map.json",
                                "generation_config.json",
                                "models/punctuation/vietnamese-punc-cap-denorm-v1"
                        )
                )
        ));
    }

    public static final class ModelOption {
        public final String displayName;
        public final PostProcessConfig.ModelConfig config;

        public ModelOption(String displayName, PostProcessConfig.ModelConfig config) {
            this.displayName = displayName;
            this.config = config;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }
}
