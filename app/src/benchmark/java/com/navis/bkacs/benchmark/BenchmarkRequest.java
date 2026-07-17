package com.navis.bkacs.benchmark;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.nio.file.Path;
import java.nio.file.Paths;

public final class BenchmarkRequest {
    @SerializedName("schema_version")
    public int schemaVersion;
    public String model;
    public String configuration;
    public String representation;
    public String provider;
    @SerializedName("artifact_directory")
    public String artifactDirectory;
    @SerializedName("fixture_manifest")
    public String fixtureManifest;
    @SerializedName("run_index")
    public int runIndex;
    @SerializedName("warmup_iterations")
    public int warmupIterations;
    @SerializedName("measurement_iterations")
    public int measurementIterations;

    public static BenchmarkRequest fromJson(String json) {
        BenchmarkRequest request = new Gson().fromJson(json, BenchmarkRequest.class);
        request.validate();
        return request;
    }

    public boolean isCpu() {
        return "onnxruntime-cpu".equals(provider);
    }

    public void validate() {
        if (schemaVersion != 1) {
            throw new IllegalArgumentException("Benchmark request schema_version must be 1");
        }
        if (!("zipformer".equals(model) || "vpcd".equals(model))) {
            throw new IllegalArgumentException("Unsupported benchmark model: " + model);
        }
        if (!BenchmarkConfiguration.all().contains(configuration)) {
            throw new IllegalArgumentException("Unsupported benchmark configuration: " + configuration);
        }
        if (!BenchmarkConfiguration.providerFor(configuration).equals(provider)) {
            throw new IllegalArgumentException("Configuration and provider do not match");
        }
        if (!BenchmarkConfiguration.representationFor(configuration).equals(representation)) {
            throw new IllegalArgumentException("Configuration and representation do not match");
        }
        if (!BenchmarkConfiguration.artifactDirectoryFor(configuration).equals(artifactDirectory)) {
            throw new IllegalArgumentException("Configuration and artifact directory do not match");
        }
        if (runIndex < 1 || runIndex > 3) {
            throw new IllegalArgumentException("run_index must be between 1 and 3");
        }
        if (warmupIterations != 10 || measurementIterations != 100) {
            throw new IllegalArgumentException("Benchmark requires exactly 10 warmups and 100 measurements");
        }
        requireRelativePath(artifactDirectory, "artifact_directory");
        requireRelativePath(fixtureManifest, "fixture_manifest");
    }

    private static void requireRelativePath(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " is required");
        }
        Path path = Paths.get(value);
        if (path.isAbsolute() || path.normalize().startsWith("..")) {
            throw new IllegalArgumentException(field + " must be payload-relative");
        }
    }
}
