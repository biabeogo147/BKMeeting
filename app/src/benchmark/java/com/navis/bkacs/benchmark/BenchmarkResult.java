package com.navis.bkacs.benchmark;

import android.os.Build;

import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

public final class BenchmarkResult {
    @SerializedName("schema_version")
    public final int schemaVersion = 1;
    public final String model;
    public final String configuration;
    @SerializedName("run_index")
    public final int runIndex;
    @SerializedName("execution_provider")
    public final String executionProvider;
    @SerializedName("strict_npu")
    public final boolean strictNpu;
    @SerializedName("quality_passed")
    public final boolean qualityPassed;
    @SerializedName("quality_contract")
    public final String qualityContract;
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
            boolean runtimeOutputValid
    ) {
        this.model = request.model;
        this.configuration = request.configuration;
        this.runIndex = request.runIndex;
        this.executionProvider = request.provider;
        this.strictNpu = "qnn-htp".equals(request.provider);
        this.qualityPassed = runtimeOutputValid;
        this.qualityContract = "finite-model-output";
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
