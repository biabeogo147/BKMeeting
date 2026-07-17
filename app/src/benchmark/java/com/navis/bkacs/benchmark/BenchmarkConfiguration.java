package com.navis.bkacs.benchmark;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class BenchmarkConfiguration {
    public static final String FP32_CPU = "fp32-fixed-shape-onnxruntime-cpu";
    public static final String QDQ_CPU = "aimet-int8-int16-encoder-matmul-onnxruntime-cpu";
    public static final String QNN_HTP_NPU = "aimet-int8-int16-encoder-matmul-aihub-qnn-htp";

    private static final List<String> ALL = Collections.unmodifiableList(
            Arrays.asList(FP32_CPU, QDQ_CPU, QNN_HTP_NPU)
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
        if (FP32_CPU.equals(configuration) || QDQ_CPU.equals(configuration)) {
            return "onnxruntime-cpu";
        }
        throw new IllegalArgumentException("Unsupported benchmark configuration: " + configuration);
    }

    public static String representationFor(String configuration) {
        if (FP32_CPU.equals(configuration)) {
            return "fp32-onnx";
        }
        if (QDQ_CPU.equals(configuration)) {
            return "aimet-qdq-onnx";
        }
        if (QNN_HTP_NPU.equals(configuration)) {
            return "epcontext";
        }
        throw new IllegalArgumentException("Unsupported benchmark configuration: " + configuration);
    }

    public static String artifactDirectoryFor(String configuration) {
        if (FP32_CPU.equals(configuration)) {
            return "components/fp32";
        }
        if (QDQ_CPU.equals(configuration)) {
            return "components/qdq";
        }
        if (QNN_HTP_NPU.equals(configuration)) {
            return "components/compiled";
        }
        throw new IllegalArgumentException("Unsupported benchmark configuration: " + configuration);
    }
}
