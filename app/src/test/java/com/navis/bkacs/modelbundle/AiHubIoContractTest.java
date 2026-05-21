package com.navis.bkacs.modelbundle;

import org.junit.Assert;
import org.junit.Test;

public class AiHubIoContractTest {
    @Test
    public void fromJson_parsesTypedIoContractAndSpecialHandling() {
        AiHubIoContract contract = AiHubIoContract.fromJson("{"
                + "\"target_runtime\":\"precompiled_qnn_onnx\","
                + "\"inputs\":["
                + "{\"name\":\"x\",\"shape\":[1,2009,80],\"dtype\":\"float32\",\"source_dtype\":\"float32\"},"
                + "{\"name\":\"x_lens\",\"shape\":[1],\"dtype\":\"int32\",\"source_dtype\":\"int64\"}"
                + "],"
                + "\"outputs\":["
                + "{\"name\":\"output_0\",\"shape\":[1,501,512],\"dtype\":\"float32\"}"
                + "],"
                + "\"special_handling\":[\"truncate_64bit_io required\"]"
                + "}");

        Assert.assertTrue(contract.isPresent());
        Assert.assertEquals("precompiled_qnn_onnx", contract.targetRuntime);
        Assert.assertTrue(contract.requiresTruncate64BitIo());
        Assert.assertTrue(contract.requiresInt32Input("x_lens"));
        Assert.assertFalse(contract.requiresInt32Input("x"));
        Assert.assertArrayEquals(new long[]{1L, 2009L, 80L}, contract.findInput("x").shape);
        Assert.assertEquals("float32", contract.findOutput("output_0").dtype);
    }

    @Test
    public void none_returnsEmptyContractWithoutTypedOverrides() {
        AiHubIoContract contract = AiHubIoContract.none();

        Assert.assertFalse(contract.isPresent());
        Assert.assertFalse(contract.requiresTruncate64BitIo());
        Assert.assertFalse(contract.requiresInt32Input("input_ids"));
        Assert.assertNull(contract.findInput("missing"));
    }
}
