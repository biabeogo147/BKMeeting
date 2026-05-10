package com.navis.bkacs.postprocess.catalog;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import java.util.Arrays;
import java.util.List;

public final class PunctuationModelCatalog {
    private PunctuationModelCatalog() {
    }

    public static List<ModelOption> all() {
        return Arrays.asList(
                new ModelOption(
                        "vietnamese-punc-cap-denorm-v1 (vpcd balanced)",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "models/punctuation/vpcd/vpcd_balanced",
                                "bundle_manifest.json",
                                "models/punctuation/vpcd/vpcd_balanced"
                        )
                ),
                new ModelOption(
                        "vietnamese-punc-cap-denorm-v1 (qnn fixed 1024x128)",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "models/punctuation/vpcd/qnn_fixed_1024x128",
                                "bundle_manifest.json",
                                "models/punctuation/vpcd/qnn_fixed_1024x128"
                        )
                )
        );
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
