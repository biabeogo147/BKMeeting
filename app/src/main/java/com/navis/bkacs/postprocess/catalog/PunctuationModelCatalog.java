package com.navis.bkacs.postprocess.catalog;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import java.util.Collections;
import java.util.List;

public final class PunctuationModelCatalog {
    private PunctuationModelCatalog() {
    }

    public static List<ModelOption> all() {
        return Collections.singletonList(
                new ModelOption(
                        "vietnamese-punc-cap-denorm-v1 (vpcd balanced)",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "models/punctuation/vpcd",
                                "bundle_manifest.json",
                                "models/punctuation/vpcd"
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
