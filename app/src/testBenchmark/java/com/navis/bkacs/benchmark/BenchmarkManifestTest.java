package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class BenchmarkManifestTest {
    @Test
    public void resolvesFixtureFilesFromCanonicalRepositoryRoot() throws Exception {
        Path payloadRoot = Files.createTempDirectory("benchmark-payload");
        Path repositoryRoot = payloadRoot.resolve("model-repository");
        Files.createDirectories(repositoryRoot);
        BenchmarkRequest request = BenchmarkRequest.fromJson("{"
                + "\"schema_version\":1,"
                + "\"model\":\"zipformer\","
                + "\"configuration\":\"fp32-fixed-shape-onnxruntime-cpu\","
                + "\"representation\":\"onnx-fp32-fixed-shape\","
                + "\"provider\":\"onnxruntime-cpu\","
                + "\"model_repository_directory\":\"model-repository\","
                + "\"fixture_manifest\":\"model-repository/fixtures/zipformer/fixture-manifest.json\","
                + "\"run_index\":1,"
                + "\"warmup_iterations\":10,"
                + "\"measurement_iterations\":100"
                + "}");

        assertEquals(
                repositoryRoot.toFile().getCanonicalFile(),
                OrtModelBenchmarkSession.resolveFixtureRoot(payloadRoot.toFile(), request)
        );
    }

    @Test
    public void rejectsFixtureWhoseBytesDoNotMatchManifest() throws Exception {
        Path root = Files.createTempDirectory("benchmark-manifest");
        Path fixture = root.resolve("fixtures/input.bin");
        Files.createDirectories(fixture.getParent());
        Files.write(fixture, new byte[]{0, 0, 0, 0});
        Path manifestPath = root.resolve("benchmark-manifest.json");
        Files.write(
                manifestPath,
                ("{"
                        + "\"schema_version\":1,"
                        + "\"model\":\"zipformer\","
                        + "\"fixtures\":[{\"fixture_index\":0,\"inputs\":{"
                        + "\"x\":{\"file\":\"fixtures/input.bin\",\"dtype\":\"<f4\","
                        + "\"shape\":[1],\"checksum\":\"df3f619804a92fdb4057192dc43dd748ea778adc52bc498ce80524c014b81119\"}"
                        + "},\"expected_output\":{}}]}"
                ).getBytes(StandardCharsets.UTF_8)
        );
        BenchmarkManifest manifest = BenchmarkManifest.fromFile(manifestPath.toFile());
        manifest.verifyFiles(root.toFile());

        Files.write(fixture, "changed".getBytes(StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class, () -> manifest.verifyFiles(root.toFile()));
    }
}
