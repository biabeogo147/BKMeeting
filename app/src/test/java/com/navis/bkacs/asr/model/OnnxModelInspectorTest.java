package com.navis.bkacs.asr.model;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.TensorInfo;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

public class OnnxModelInspectorTest {
    @Test
    public void classifyEncoderOutputs_prefersRankThreeFloatTensorOverLengthTensor() throws Exception {
        Map<String, NodeInfo> outputInfo = new LinkedHashMap<>();
        outputInfo.put("output_1", new NodeInfo("output_1", createTensorInfo(new long[]{1}, 6)));
        outputInfo.put("output_0", new NodeInfo("output_0", createTensorInfo(new long[]{1, 501, 512}, 1)));

        Object classification = invokeClassifyEncoderOutputs(outputInfo);

        Assert.assertEquals("output_0", readField(classification, "encoderOutput"));
        Assert.assertEquals("output_1", readField(classification, "encoderOutputLens"));
        Assert.assertEquals(512, readIntField(classification, "encoderOutputDim"));
    }

    @Test
    public void classifyEncoderOutputs_fallsBackToNameHeuristicsWhenTensorRanksAreMissing() throws Exception {
        Map<String, NodeInfo> outputInfo = new LinkedHashMap<>();
        outputInfo.put("encoder_out", new NodeInfo("encoder_out", createTensorInfo(new long[0], 1)));
        outputInfo.put("encoder_out_lens", new NodeInfo("encoder_out_lens", createTensorInfo(new long[0], 6)));

        Object classification = invokeClassifyEncoderOutputs(outputInfo);

        Assert.assertEquals("encoder_out", readField(classification, "encoderOutput"));
        Assert.assertEquals("encoder_out_lens", readField(classification, "encoderOutputLens"));
    }

    @Test
    public void classifyEncoderOutputs_prefersIntegralRankOneTensorForLengthOverLaterFloatVector() throws Exception {
        Map<String, NodeInfo> outputInfo = new LinkedHashMap<>();
        outputInfo.put("output_0", new NodeInfo("output_0", createTensorInfo(new long[]{1}, 6)));
        outputInfo.put("output_1", new NodeInfo("output_1", createTensorInfo(new long[]{1}, 1)));
        outputInfo.put("output_2", new NodeInfo("output_2", createTensorInfo(new long[]{1, 501, 512}, 1)));

        Object classification = invokeClassifyEncoderOutputs(outputInfo);

        Assert.assertEquals("output_2", readField(classification, "encoderOutput"));
        Assert.assertEquals("output_0", readField(classification, "encoderOutputLens"));
        Assert.assertEquals(512, readIntField(classification, "encoderOutputDim"));
    }

    private static Object invokeClassifyEncoderOutputs(Map<String, NodeInfo> outputInfo) throws Exception {
        Method method = OnnxModelInspector.class.getDeclaredMethod("classifyEncoderOutputs", Map.class);
        method.setAccessible(true);
        return method.invoke(null, outputInfo);
    }

    private static String readField(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (String) field.get(target);
    }

    private static int readIntField(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(target);
    }

    private static TensorInfo createTensorInfo(long[] shape, int typeInt) throws Exception {
        Constructor<TensorInfo> constructor = TensorInfo.class.getDeclaredConstructor(long[].class, String[].class, int.class);
        constructor.setAccessible(true);
        return constructor.newInstance(shape, new String[]{""}, typeInt);
    }
}
