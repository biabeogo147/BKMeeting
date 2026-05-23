package com.navis.bkacs.asr.model;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxJavaType;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

import java.util.HashMap;
import java.util.Map;

/**
 * Inspects ONNX model sessions to detect input/output tensor names and shapes.
 * Caches results by model name for efficient reuse.
 */
public class OnnxModelInspector {
    private static final Map<String, ModelIoSpec> cache = new HashMap<>();
    
    /**
     * Model I/O specification containing tensor names and shapes.
     */
    public static class ModelIoSpec {
        // Encoder inputs
        public String encoderInputX = "x";
        public String encoderInputXLens = "x_lens";
        // Encoder outputs
        public String encoderOutput = "encoder_out";
        public String encoderOutputLens = "encoder_out_lens";
        
        // Decoder inputs
        public String decoderInputY = "y";
        public String decoderInputYLens = "y_lens";
        // Decoder outputs
        public String decoderOutput = "decoder_out";
        
        // Joiner inputs
        public String joinerInputEncoder = "encoder_out";
        public String joinerInputDecoder = "decoder_out";
        // Joiner outputs
        public String joinerOutput = "logits";
        
        // Feature dimensions
        public int numMelBins = 80;
        public int encoderOutputDim = 512; // Will be detected from model
        public int decoderOutputDim = 512; // Will be detected from model
        public int vocabSize = 0; // Will be detected from joiner output
        
        public ModelIoSpec() {}
    }
    
    /**
     * Inspect a set of model sessions and return I/O specification.
     * Results are cached by modelName.
     */
    public static synchronized ModelIoSpec inspect(
            String modelName,
            OrtSession encoderSession,
            OrtSession decoderSession,
            OrtSession joinerSession) throws OrtException {
        
        if (cache.containsKey(modelName)) {
            return cache.get(modelName);
        }
        
        ModelIoSpec spec = new ModelIoSpec();
        
        // Inspect encoder
        inspectEncoder(encoderSession, spec);
        
        // Inspect decoder
        inspectDecoder(decoderSession, spec);
        
        // Inspect joiner
        inspectJoiner(joinerSession, spec);
        
        cache.put(modelName, spec);
        return spec;
    }
    
    private static void inspectEncoder(OrtSession session, ModelIoSpec spec) throws OrtException {
        // Check all input names
        for (Map.Entry<String, NodeInfo> entry : session.getInputInfo().entrySet()) {
            String name = entry.getKey();
            if (name.contains("x_lens") || name.contains("length")) {
                spec.encoderInputXLens = name;
            } else if (name.contains("x") || name.contains("features")) {
                spec.encoderInputX = name;
            }
        }

        EncoderOutputClassification classification = classifyEncoderOutputs(session.getOutputInfo());
        spec.encoderOutput = classification.encoderOutput;
        spec.encoderOutputLens = classification.encoderOutputLens;
        if (classification.encoderOutputDim > 0) {
            spec.encoderOutputDim = classification.encoderOutputDim;
        }
    }
    
    private static void inspectDecoder(OrtSession session, ModelIoSpec spec) throws OrtException {
        for (Map.Entry<String, NodeInfo> entry : session.getInputInfo().entrySet()) {
            String name = entry.getKey();
            if (name.contains("y_lens") || name.contains("length")) {
                spec.decoderInputYLens = name;
            } else if (name.contains("y") || name.contains("token")) {
                spec.decoderInputY = name;
            }
        }
        
        for (Map.Entry<String, NodeInfo> entry : session.getOutputInfo().entrySet()) {
            String name = entry.getKey();
            if (name.contains("out") || name.contains("decoder")) {
                spec.decoderOutput = name;
                TensorInfo tensorInfo = (TensorInfo) entry.getValue().getInfo();
                long[] shape = tensorInfo.getShape();
                if (shape.length >= 3) {
                    spec.decoderOutputDim = (int) shape[2];
                }
            }
        }
    }
    
    private static void inspectJoiner(OrtSession session, ModelIoSpec spec) throws OrtException {
        for (Map.Entry<String, NodeInfo> entry : session.getInputInfo().entrySet()) {
            String name = entry.getKey();
            if (name.contains("encoder") || name.contains("enc")) {
                spec.joinerInputEncoder = name;
            } else if (name.contains("decoder") || name.contains("dec")) {
                spec.joinerInputDecoder = name;
            }
        }
        
        for (Map.Entry<String, NodeInfo> entry : session.getOutputInfo().entrySet()) {
            String name = entry.getKey();
            if (name.contains("logit") || name.contains("out")) {
                spec.joinerOutput = name;
                TensorInfo tensorInfo = (TensorInfo) entry.getValue().getInfo();
                long[] shape = tensorInfo.getShape();
                // Joiner output shape: [batch, time, vocab]
                if (shape.length >= 3) {
                    spec.vocabSize = (int) shape[shape.length - 1];
                }
            }
        }
    }
    
    /**
     * Clear the inspection cache.
     */
    public static synchronized void clearCache() {
        cache.clear();
    }

    static EncoderOutputClassification classifyEncoderOutputs(Map<String, NodeInfo> outputInfo) {
        EncoderOutputClassification classification = new EncoderOutputClassification();
        if (outputInfo == null || outputInfo.isEmpty()) {
            return classification;
        }

        for (Map.Entry<String, NodeInfo> entry : outputInfo.entrySet()) {
            TensorInfo tensorInfo = entry.getValue() == null ? null : asTensorInfo(entry.getValue());
            if (tensorInfo == null) {
                continue;
            }
            long[] shape = tensorInfo.getShape();
            if (shape.length >= 3 && isFloatingTensor(tensorInfo.type)) {
                classification.encoderOutput = entry.getKey();
                classification.encoderOutputDim = (int) shape[shape.length - 1];
                break;
            }
        }

        for (Map.Entry<String, NodeInfo> entry : outputInfo.entrySet()) {
            TensorInfo tensorInfo = entry.getValue() == null ? null : asTensorInfo(entry.getValue());
            if (tensorInfo == null) {
                continue;
            }
            long[] shape = tensorInfo.getShape();
            if (shape.length == 1 && isIntegralTensor(tensorInfo.type)) {
                classification.encoderOutputLens = entry.getKey();
                break;
            }
        }

        for (Map.Entry<String, NodeInfo> entry : outputInfo.entrySet()) {
            String name = entry.getKey();
            TensorInfo tensorInfo = entry.getValue() == null ? null : asTensorInfo(entry.getValue());
            long[] shape = tensorInfo == null ? new long[0] : tensorInfo.getShape();

            if (classification.encoderOutput.equals("encoder_out") && shape.length >= 3) {
                classification.encoderOutput = name;
                classification.encoderOutputDim = (int) shape[shape.length - 1];
                continue;
            }

            if (classification.encoderOutputLens.equals("encoder_out_lens") && shape.length == 1) {
                classification.encoderOutputLens = name;
                continue;
            }

            if (classification.encoderOutputLens.isEmpty()
                    && (name.contains("lens") || name.contains("length"))) {
                classification.encoderOutputLens = name;
                continue;
            }

            if (classification.encoderOutput.isEmpty()
                    && (name.contains("out") || name.contains("encoder"))) {
                classification.encoderOutput = name;
                if (shape.length >= 3) {
                    classification.encoderOutputDim = (int) shape[shape.length - 1];
                }
            }
        }

        return classification;
    }

    private static TensorInfo asTensorInfo(NodeInfo nodeInfo) {
        if (nodeInfo == null || !(nodeInfo.getInfo() instanceof TensorInfo)) {
            return null;
        }
        return (TensorInfo) nodeInfo.getInfo();
    }

    private static boolean isFloatingTensor(OnnxJavaType type) {
        return type == OnnxJavaType.FLOAT || type == OnnxJavaType.DOUBLE || type == OnnxJavaType.FLOAT16;
    }

    private static boolean isIntegralTensor(OnnxJavaType type) {
        return type == OnnxJavaType.INT8
                || type == OnnxJavaType.INT16
                || type == OnnxJavaType.INT32
                || type == OnnxJavaType.INT64
                || type == OnnxJavaType.UINT8;
    }

    static final class EncoderOutputClassification {
        String encoderOutput = "encoder_out";
        String encoderOutputLens = "encoder_out_lens";
        int encoderOutputDim = 0;
    }
}
