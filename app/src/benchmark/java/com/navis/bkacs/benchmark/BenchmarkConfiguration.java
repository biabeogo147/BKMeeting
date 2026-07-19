package com.navis.bkacs.benchmark;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class BenchmarkConfiguration {
    public static final String FP32_CPU = "fp32-fixed-shape-onnxruntime-cpu";
    public static final String QNN_HTP_NPU = "aimet-int8-int16-encoder-matmul-aihub-qnn-htp";

    private static final List<String> ALL = Collections.unmodifiableList(
            Arrays.asList(FP32_CPU, QNN_HTP_NPU)
    );

    private BenchmarkConfiguration() {
    }

    public static List<String> all() {
        return ALL;
    }

    public static String providerFor(String configuration) {
        if (QNN_HTP_NPU.equals(configuration)) {
            return "qnn-htp";
        }
        if (FP32_CPU.equals(configuration)) {
            return "onnxruntime-cpu";
        }
        throw new IllegalArgumentException("Unsupported benchmark configuration: " + configuration);
    }

    public static String representationFor(String configuration) {
        if (FP32_CPU.equals(configuration)) {
            return "onnx-fp32-fixed-shape";
        }
        if (QNN_HTP_NPU.equals(configuration)) {
            return "onnx-epcontext-external-binary";
        }
        throw new IllegalArgumentException("Unsupported benchmark configuration: " + configuration);
    }

    public static String artifactConfigurationFor(String configuration) {
        if (FP32_CPU.equals(configuration)) {
            return "fp32-fixed-shape";
        }
        if (QNN_HTP_NPU.equals(configuration)) {
            return "aimet-int8-int16-encoder-matmul";
        }
        throw new IllegalArgumentException("Unsupported benchmark configuration: " + configuration);
    }
}
