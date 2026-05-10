package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

public class ExecutionModeTest {
    @Test
    public void fromName_defaultsToCpuOnlyForBlankOrUnknownValues() {
        Assert.assertEquals(ExecutionMode.CPU_ONLY, ExecutionMode.fromName(null));
        Assert.assertEquals(ExecutionMode.CPU_ONLY, ExecutionMode.fromName(""));
        Assert.assertEquals(ExecutionMode.CPU_ONLY, ExecutionMode.fromName("not-a-mode"));
    }

    @Test
    public void fromName_acceptsKnownValuesCaseInsensitively() {
        Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, ExecutionMode.fromName("auto_qnn_htp_then_cpu"));
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, ExecutionMode.fromName("QNN_HTP_STRICT"));
        Assert.assertEquals(ExecutionMode.QNN_CPU_TEST, ExecutionMode.fromName("qnn_cpu_test"));
    }
}
