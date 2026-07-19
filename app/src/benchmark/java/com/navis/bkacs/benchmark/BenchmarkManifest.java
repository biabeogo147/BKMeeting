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
        if (fixtures == null || fixtures.isEmpty()) {
            throw new IllegalArgumentException("Benchmark manifest must contain fixtures");
        }
    }

    public void verifyFiles(File payloadRoot) throws IOException {
        File root = payloadRoot.getCanonicalFile();
        for (Fixture fixture : fixtures) {
            if (fixture.inputs == null || fixture.inputs.isEmpty()) {
                throw new IllegalArgumentException("Every benchmark fixture must contain inputs");
            }
            for (Tensor tensor : fixture.inputs.values()) {
                verifyFile(root, tensor.file, tensor.checksum, -1L);
            }
        }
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
