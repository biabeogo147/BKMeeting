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
                                "encoder-epoch-20-avg-10.onnx",
                                "decoder-epoch-20-avg-10.onnx",
                                "joiner-epoch-20-avg-10.onnx",
                                "tokens.txt",
                                "models/asr/zipformer/fp32"
                        )
                ),
                new ModelOption(
                        "zipformer/int8",
                        new AsrConfig.ModelConfig(
                                "zipformer/int8",
                                "models/asr/zipformer/int8",
                                "encoder-epoch-20-avg-10.int8.onnx",
                                "decoder-epoch-20-avg-10.int8.onnx",
                                "joiner-epoch-20-avg-10.int8.onnx",
                                "tokens.txt",
                                "models/asr/zipformer/int8"
                        )
                ),
                new ModelOption(
                        "vietasr-finetune/fp32",
                        new AsrConfig.ModelConfig(
                                "vietasr-finetune/fp32",
                                "models/asr/vietasr-finetune/fp32",
                                "encoder-epoch-20-avg-1.onnx",
                                "decoder-epoch-20-avg-1.onnx",
                                "joiner-epoch-20-avg-1.onnx",
                                "tokens.txt",
                                "models/asr/vietasr-finetune/fp32"
                        )
                ),
                new ModelOption(
                        "vietasr-finetune/int8",
                        new AsrConfig.ModelConfig(
                                "vietasr-finetune/int8",
                                "models/asr/vietasr-finetune/int8",
                                "encoder-epoch-20-avg-1.int8.onnx",
                                "decoder-epoch-20-avg-1.int8.onnx",
                                "joiner-epoch-20-avg-1.int8.onnx",
                                "tokens.txt",
                                "models/asr/vietasr-finetune/int8"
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
