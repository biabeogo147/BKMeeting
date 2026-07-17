package com.navis.bkacs.benchmark;

import android.os.Build;

import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;
import java.util.Map;

public final class BenchmarkResult {
    @SerializedName("schema_version")
    public final int schemaVersion = 2;
    public final String model;
    public final String configuration;
    @SerializedName("run_index")
    public final int runIndex;
    @SerializedName("execution_provider")
    public final String executionProvider;
    @SerializedName("requested_provider")
    public final String requestedProvider;
    @SerializedName("qnn_backend")
    public final String qnnBackend;
    @SerializedName("cpu_fallback_disabled")
    public final boolean cpuFallbackDisabled;
    @SerializedName("htp_execution_observed")
    public final boolean htpExecutionObserved;
    @SerializedName("profiling_artifact")
    public final String profilingArtifact;
    @SerializedName("profiling_artifact_checksum")
    public final String profilingArtifactChecksum;
    @SerializedName("strict_npu")
    public final boolean strictNpu;
    @SerializedName("quality_passed")
    public final boolean qualityPassed;
    @SerializedName("quality_contract")
    public final String qualityContract;
    @SerializedName("quality_details")
    public final Map<String, Object> qualityDetails;
    @SerializedName("artifact_id")
    public final String artifactId;
    @SerializedName("payload_manifest_checksum")
    public final String payloadManifestChecksum;
    @SerializedName("latency_ms")
    public final List<Double> latencyMs;
    @SerializedName("session_creation_ms")
    public final double sessionCreationMs;
    @SerializedName("pss_after_load_kib")
    public final int pssAfterLoadKib;
    @SerializedName("pss_after_run_kib")
    public final int pssAfterRunKib;
    @SerializedName("device_fingerprint")
    public final String deviceFingerprint = Build.FINGERPRINT;
    public final String abi = Build.SUPPORTED_ABIS.length == 0 ? "unknown" : Build.SUPPORTED_ABIS[0];

    public BenchmarkResult(
            BenchmarkRequest request,
            String artifactId,
            String payloadManifestChecksum,
            List<Double> latencyMs,
            double sessionCreationMs,
            int pssAfterLoadKib,
            int pssAfterRunKib,
            boolean runtimeOutputValid,
            BenchmarkQualityValidator.Evidence qualityEvidence,
            BenchmarkPlacementEvidence placementEvidence
    ) {
        this.model = request.model;
        this.configuration = request.configuration;
        this.runIndex = request.runIndex;
        this.executionProvider = request.provider;
        this.requestedProvider = placementEvidence.requestedProvider;
        this.qnnBackend = placementEvidence.qnnBackend;
        this.cpuFallbackDisabled = placementEvidence.cpuFallbackDisabled;
        this.htpExecutionObserved = placementEvidence.htpExecutionObserved;
        this.profilingArtifact = placementEvidence.profilingArtifact;
        this.profilingArtifactChecksum = placementEvidence.profilingChecksum;
        this.strictNpu = placementEvidence.isStrictNpu();
        this.qualityPassed = runtimeOutputValid && qualityEvidence.passed;
        this.qualityContract = qualityEvidence.contract;
        this.qualityDetails = qualityEvidence.details;
        this.artifactId = artifactId;
        this.payloadManifestChecksum = payloadManifestChecksum;
        this.latencyMs = latencyMs;
        this.sessionCreationMs = sessionCreationMs;
        this.pssAfterLoadKib = pssAfterLoadKib;
        this.pssAfterRunKib = pssAfterRunKib;
    }

    public void write(File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create benchmark result directory: " + parent);
        }
        try (FileWriter writer = new FileWriter(destination)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(this, writer);
            writer.write("\n");
        }
    }
}
