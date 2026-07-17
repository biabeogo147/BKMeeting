package com.navis.bkacs.benchmark;

import java.util.Locale;

/** Records provider configuration and profiler proof for one benchmark process. */
final class BenchmarkPlacementEvidence {
    final String requestedProvider;
    final String qnnBackend;
    final boolean cpuFallbackDisabled;
    final boolean htpExecutionObserved;
    final String profilingArtifact;
    final String profilingChecksum;

    /** Create immutable provider and profiling evidence. */
    BenchmarkPlacementEvidence(
            String requestedProvider,
            String qnnBackend,
            boolean cpuFallbackDisabled,
            boolean htpExecutionObserved,
            String profilingArtifact,
            String profilingChecksum
    ) {
        this.requestedProvider = requestedProvider;
        this.qnnBackend = qnnBackend;
        this.cpuFallbackDisabled = cpuFallbackDisabled;
        this.htpExecutionObserved = htpExecutionObserved;
        this.profilingArtifact = profilingArtifact;
        this.profilingChecksum = profilingChecksum;
    }

    /** Return non-NPU evidence for an ONNX Runtime CPU session. */
    static BenchmarkPlacementEvidence cpu() {
        return new BenchmarkPlacementEvidence(
                "onnxruntime-cpu", "", false, false, "", ""
        );
    }

    /** Detect a profiled model node executed by the QNN Execution Provider. */
    static boolean observesHtpExecution(String profileJson) {
        String normalized = profileJson == null
                ? ""
                : profileJson.toLowerCase(Locale.ROOT);
        return normalized.contains("qnnexecutionprovider");
    }

    /** Return whether the strict NPU contract has complete runtime proof. */
    boolean isStrictNpu() {
        return "qnn-htp".equals(requestedProvider)
                && "libQnnHtp.so".equals(qnnBackend)
                && cpuFallbackDisabled
                && htpExecutionObserved
                && profilingArtifact != null
                && !profilingArtifact.isEmpty()
                && profilingChecksum != null
                && !profilingChecksum.isEmpty();
    }
}
