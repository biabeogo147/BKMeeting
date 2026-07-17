package com.navis.bkacs.benchmark;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class BenchmarkManifest {
    @SerializedName("schema_version")
    public int schemaVersion;
    public String model;
    @SerializedName("artifact_id")
    public String artifactId;
    public List<Component> components = Collections.emptyList();
    public List<Fixture> fixtures = Collections.emptyList();

    public static BenchmarkManifest fromFile(File path) throws IOException {
        String json = new String(Files.readAllBytes(path.toPath()), StandardCharsets.UTF_8);
        BenchmarkManifest manifest = new Gson().fromJson(json, BenchmarkManifest.class);
        manifest.validate();
        return manifest;
    }

    public void validate() {
        if (schemaVersion != 1) {
            throw new IllegalArgumentException("Benchmark manifest schema_version must be 1");
        }
        if (!("zipformer".equals(model) || "vpcd".equals(model))) {
            throw new IllegalArgumentException("Unsupported benchmark manifest model: " + model);
        }
        if (artifactId == null || artifactId.trim().isEmpty()) {
            throw new IllegalArgumentException("Benchmark artifact_id is required");
        }
        if (fixtures == null || fixtures.isEmpty()) {
            throw new IllegalArgumentException("Benchmark manifest must contain fixtures");
        }
        if (components == null || components.isEmpty()) {
            throw new IllegalArgumentException("Benchmark manifest must contain components");
        }
    }

    public void verifyFiles(File payloadRoot) throws IOException {
        File root = payloadRoot.getCanonicalFile();
        for (Component component : components) {
            verifyFile(root, component.file, component.checksum, component.sizeBytes);
        }
        for (Fixture fixture : fixtures) {
            if (fixture.inputs == null || fixture.inputs.isEmpty()) {
                throw new IllegalArgumentException("Every benchmark fixture must contain inputs");
            }
            for (Tensor tensor : fixture.inputs.values()) {
                verifyFile(root, tensor.file, tensor.checksum, -1L);
            }
        }
    }

    /** Resolve one declared component role below the verified payload root. */
    public File componentFile(File payloadRoot, String role) throws IOException {
        File root = payloadRoot.getCanonicalFile();
        for (Component component : components) {
            if (role.equals(component.role)) {
                File file = new File(root, component.file).getCanonicalFile();
                if (!file.toPath().startsWith(root.toPath()) || !file.isFile()) {
                    throw new IllegalArgumentException("Component is missing or escapes payload: " + role);
                }
                return file;
            }
        }
        throw new IllegalArgumentException("Benchmark component role is unavailable: " + role);
    }

    private static void verifyFile(
            File payloadRoot,
            String relativePath,
            String expectedChecksum,
            long expectedSize
    ) throws IOException {
        File file = new File(payloadRoot, relativePath).getCanonicalFile();
        if (!file.toPath().startsWith(payloadRoot.toPath()) || !file.isFile()) {
            throw new IllegalArgumentException("Manifest file is missing or escapes payload: " + relativePath);
        }
        if (expectedSize >= 0 && file.length() != expectedSize) {
            throw new IllegalArgumentException("Manifest file size does not match: " + relativePath);
        }
        if (expectedChecksum == null || !expectedChecksum.equals(PayloadDigest.sha256(file))) {
            throw new IllegalArgumentException("Manifest checksum does not match: " + relativePath);
        }
    }

    public static final class Component {
        public String role;
        public String file;
        public String checksum;
        @SerializedName("size_bytes")
        public long sizeBytes;
    }

    public static final class Fixture {
        @SerializedName("fixture_index")
        public int fixtureIndex;
        public Map<String, Tensor> inputs;
        @SerializedName("expected_output")
        public Map<String, Object> expectedOutput;
    }

    public static final class Tensor {
        public String file;
        public String dtype;
        public long[] shape;
        public String checksum;
    }
}
