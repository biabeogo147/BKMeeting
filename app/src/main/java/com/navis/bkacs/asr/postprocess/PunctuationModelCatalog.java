package com.navis.bkacs.asr.postprocess;

import com.navis.bkacs.asr.api.RecognizerConfig;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PunctuationModelCatalog {
    private PunctuationModelCatalog() {
    }

    public static List<ModelOption> all() {
        return Collections.unmodifiableList(Arrays.asList(
                new ModelOption(
                        "dragonSwing/vibert-capu",
                        new RecognizerConfig.PostProcessConfig.ModelConfig(
                                "dragonSwing/vibert-capu",
                                "https://huggingface.co/dragonSwing/vibert-capu",
                                "assets://postprocess/vibert-capu"
                        )
                ),
                new ModelOption(
                        "tourmii/vietnamese-punc-cap-denorm-v1",
                        new RecognizerConfig.PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "https://huggingface.co/tourmii/vietnamese-punc-cap-denorm-v1",
                                "assets://postprocess/vietnamese-punc-cap-denorm-v1"
                        )
                )
        ));
    }

    public static final class ModelOption {
        public final String displayName;
        public final RecognizerConfig.PostProcessConfig.ModelConfig config;

        public ModelOption(String displayName, RecognizerConfig.PostProcessConfig.ModelConfig config) {
            this.displayName = displayName;
            this.config = config;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }
}
