package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class BenchmarkManifestTest {
    @Test
    public void rejectsComponentWhoseBytesDoNotMatchPayloadManifest() throws Exception {
        Path root = Files.createTempDirectory("benchmark-manifest");
        Path component = root.resolve("components/fp32/model.onnx");
        Files.createDirectories(component.getParent());
        Files.write(component, "abc".getBytes(StandardCharsets.UTF_8));
        Path fixture = root.resolve("fixtures/input.bin");
        Files.createDirectories(fixture.getParent());
        Files.write(fixture, new byte[]{0, 0, 0, 0});
        Path manifestPath = root.resolve("benchmark-manifest.json");
        Files.write(
                manifestPath,
                ("{"
                        + "\"schema_version\":1,"
                        + "\"model\":\"zipformer\","
                        + "\"artifact_id\":\"artifact\","
                        + "\"components\":[{"
                        + "\"role\":\"fp32_model\","
                        + "\"file\":\"components/fp32/model.onnx\","
                        + "\"checksum\":\"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad\","
                        + "\"size_bytes\":3}],"
                        + "\"fixtures\":[{\"fixture_index\":0,\"inputs\":{"
                        + "\"x\":{\"file\":\"fixtures/input.bin\",\"dtype\":\"<f4\","
                        + "\"shape\":[1],\"checksum\":\"df3f619804a92fdb4057192dc43dd748ea778adc52bc498ce80524c014b81119\"}"
                        + "},\"expected_output\":{}}]}"
                ).getBytes(StandardCharsets.UTF_8)
        );
        BenchmarkManifest manifest = BenchmarkManifest.fromFile(manifestPath.toFile());
        manifest.verifyFiles(root.toFile());

        Files.write(component, "changed".getBytes(StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class, () -> manifest.verifyFiles(root.toFile()));
    }
}
