package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BenchmarkPlacementEvidenceTest {
    @Test
    public void requiresQnnExecutionProviderEventForHtpProof() {
        String qnnProfile = "[{\"cat\":\"Node\",\"args\":{" 
                + "\"provider\":\"QNNExecutionProvider\"}}]";
        String cpuProfile = "[{\"cat\":\"Node\",\"args\":{" 
                + "\"provider\":\"CPUExecutionProvider\"}}]";

        assertTrue(BenchmarkPlacementEvidence.observesHtpExecution(qnnProfile));
        assertFalse(BenchmarkPlacementEvidence.observesHtpExecution(cpuProfile));
        assertFalse(BenchmarkPlacementEvidence.observesHtpExecution(""));
    }
}
