package com.navis.bkacs.modelartifact;

import com.navis.bkacs.runtime.RuntimeTargetProfile;

import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

public class ModelArtifactRepositoryTest {
    private static final String ARTIFACT_ID =
            "zipformer__q-aimet-int8-int16-encoder-matmul__s-enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder";

    @Test
    public void resolvesChecksummedComponentsFromCanonicalRepository() throws Exception {
        byte[] encoder = "epcontext".getBytes(StandardCharsets.UTF_8);
        byte[] context = "context".getBytes(StandardCharsets.UTF_8);
        Map<String, byte[]> assets = repositoryAssets(encoder, context);
        File filesDir = Files.createTempDirectory("model-artifact-repository").toFile();
        ModelArtifactRepository repository = new ModelArtifactRepository(
                path -> new ByteArrayInputStream(assets.get(path)),
                filesDir
        );

        ResolvedModelArtifact resolved = repository.resolve(
                "zipformer",
                RuntimeTargetProfile.ARM64_QNN_PACKAGED
        );

        Assert.assertEquals(ARTIFACT_ID, resolved.descriptor.artifactId);
        Assert.assertArrayEquals(
                encoder,
                Files.readAllBytes(resolved.requireComponent("encoder").toPath())
        );
        Assert.assertArrayEquals(
                context,
                Files.readAllBytes(resolved.requireComponent("encoder_external_data").toPath())
        );
        Assert.assertEquals(
                resolved.requireComponent("encoder").getParentFile(),
                resolved.requireComponent("encoder_external_data").getParentFile()
        );
    }

    @Test
    public void rejectsComponentBytesThatDoNotMatchManifestChecksum() throws Exception {
        Map<String, byte[]> assets = repositoryAssets(
                "tampered".getBytes(StandardCharsets.UTF_8),
                "context".getBytes(StandardCharsets.UTF_8)
        );
        File filesDir = Files.createTempDirectory("model-artifact-checksum").toFile();
        ModelArtifactRepository repository = new ModelArtifactRepository(
                path -> new ByteArrayInputStream(assets.get(path)),
                filesDir
        );

        IllegalStateException error = Assert.assertThrows(
                IllegalStateException.class,
                () -> repository.resolve("zipformer", RuntimeTargetProfile.ARM64_QNN_PACKAGED)
        );

        Assert.assertTrue(error.getMessage().contains("checksum"));
    }

    private static Map<String, byte[]> repositoryAssets(byte[] encoder, byte[] context) {
        String encoderChecksum = ModelArtifactRepository.sha256(
                "epcontext".getBytes(StandardCharsets.UTF_8)
        );
        String contextChecksum = ModelArtifactRepository.sha256(context);
        String index = "{\"schema_version\":1,\"artifacts\":[{"
                + "\"model\":\"zipformer\","
                + "\"configuration\":\"aimet-int8-int16-encoder-matmul\","
                + "\"artifact_id\":\"" + ARTIFACT_ID + "\","
                + "\"manifest\":\"manifests/zipformer/aimet-int8-int16-encoder-matmul/qnn-htp.json\","
                + "\"representation\":\"onnx-epcontext-external-binary\","
                + "\"execution_target\":\"qnn-htp\","
                + "\"build_surfaces\":[\"qnnOfficialArm64\",\"benchmark\"]"
                + "}]}";
        String manifest = "{\"schema_version\":2,\"artifact_id\":\"" + ARTIFACT_ID + "\","
                + "\"components\":["
                + component(
                        "encoder",
                        "artifacts/zipformer/aimet-int8-int16-encoder-matmul/qnn-htp/encoder.onnx",
                        "onnx-epcontext",
                        "qnn-htp",
                        encoderChecksum
                )
                + ","
                + component(
                        "encoder_external_data",
                        "artifacts/zipformer/aimet-int8-int16-encoder-matmul/qnn-htp/model.bin",
                        "qnn-context-binary",
                        "qnn-htp",
                        contextChecksum
                )
                + "]}";
        Map<String, byte[]> assets = new LinkedHashMap<>();
        assets.put("model-repository/model-index.json", index.getBytes(StandardCharsets.UTF_8));
        assets.put(
                "model-repository/manifests/zipformer/aimet-int8-int16-encoder-matmul/qnn-htp.json",
                manifest.getBytes(StandardCharsets.UTF_8)
        );
        assets.put(
                "model-repository/artifacts/zipformer/aimet-int8-int16-encoder-matmul/qnn-htp/encoder.onnx",
                encoder
        );
        assets.put(
                "model-repository/artifacts/zipformer/aimet-int8-int16-encoder-matmul/qnn-htp/model.bin",
                context
        );
        return assets;
    }

    private static String component(
            String role,
            String file,
            String format,
            String target,
            String checksum
    ) {
        return "{"
                + "\"role\":\"" + role + "\","
                + "\"file\":\"" + file + "\","
                + "\"format\":\"" + format + "\","
                + "\"precision\":\"int8/int16\","
                + "\"quantization_engine\":\"aimet\","
                + "\"quantization_scope\":\"encoder-matmul\","
                + "\"execution_target\":\"" + target + "\","
                + "\"checksum\":\"" + checksum + "\""
                + "}";
    }
}
