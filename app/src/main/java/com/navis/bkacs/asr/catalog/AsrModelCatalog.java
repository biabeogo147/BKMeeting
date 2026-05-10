package com.navis.bkacs.asr.catalog;

import com.navis.bkacs.asr.api.AsrConfig;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AsrModelCatalog {
    private AsrModelCatalog() {
    }

    public static List<ModelOption> all() {
        return Collections.unmodifiableList(Arrays.asList(
                new ModelOption(
                        "zipformer/fp32",
                        new AsrConfig.ModelConfig(
                                "zipformer/fp32",
                                "models/asr/zipformer/fp32",
                                "bundle_manifest.json",
                                "models/asr/zipformer/fp32"
                        )
                ),
                new ModelOption(
                        "zipformer/qnn_u16u8",
                        new AsrConfig.ModelConfig(
                                "zipformer/qnn_u16u8",
                                "models/asr/zipformer/qnn_u16u8",
                                "bundle_manifest.json",
                                "models/asr/zipformer/qnn_u16u8"
                        )
                )
        ));
    }

    public static final class ModelOption {
        public final String name;
        public final AsrConfig.ModelConfig config;

        public ModelOption(String name, AsrConfig.ModelConfig config) {
            this.name = name;
            this.config = config;
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
