package com.navis.bkacs.asr.catalog;

import com.navis.bkacs.asr.api.RecognizerConfig;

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
                        new RecognizerConfig.ModelConfig(
                                "zipformer/fp32",
                                "zipformer",
                                "encoder-epoch-20-avg-10.onnx",
                                "decoder-epoch-20-avg-10.onnx",
                                "joiner-epoch-20-avg-10.onnx",
                                "tokens.txt",
                                "models/zipformer/fp32"
                        )
                ),
                new ModelOption(
                        "zipformer/int8",
                        new RecognizerConfig.ModelConfig(
                                "zipformer/int8",
                                "zipformer",
                                "encoder-epoch-20-avg-10.int8.onnx",
                                "decoder-epoch-20-avg-10.int8.onnx",
                                "joiner-epoch-20-avg-10.int8.onnx",
                                "tokens.txt",
                                "models/zipformer/int8"
                        )
                ),
                new ModelOption(
                        "vietasr-finetune/fp32",
                        new RecognizerConfig.ModelConfig(
                                "vietasr-finetune/fp32",
                                "vietasr-finetune",
                                "encoder-epoch-20-avg-1.onnx",
                                "decoder-epoch-20-avg-1.onnx",
                                "joiner-epoch-20-avg-1.onnx",
                                "tokens.txt",
                                "models/vietasr-finetune/fp32"
                        )
                ),
                new ModelOption(
                        "vietasr-finetune/int8",
                        new RecognizerConfig.ModelConfig(
                                "vietasr-finetune/int8",
                                "vietasr-finetune",
                                "encoder-epoch-20-avg-1.int8.onnx",
                                "decoder-epoch-20-avg-1.int8.onnx",
                                "joiner-epoch-20-avg-1.int8.onnx",
                                "tokens.txt",
                                "models/vietasr-finetune/int8"
                        )
                )
        ));
    }

    public static final class ModelOption {
        public final String name;
        public final RecognizerConfig.ModelConfig config;

        public ModelOption(String name, RecognizerConfig.ModelConfig config) {
            this.name = name;
            this.config = config;
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
