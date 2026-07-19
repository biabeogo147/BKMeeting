package com.navis.bkacs.asr.storage;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelartifact.ModelArtifactDescriptor;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;
import com.navis.bkacs.modelartifact.ResolvedModelArtifact;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class ModelPathResolverJavaTest {
    @Test
    public void resolvesCanonicalRolesAndArtifactIdentity() throws Exception {
        ResolvedModelArtifact artifact = artifact();
        ModelPathResolver resolver = new ModelPathResolver(
                new AsrConfig.ModelConfig("zipformer"),
                model -> artifact
        );

        ModelPathResolver.ResolvedModelPaths paths = resolver.resolveModelPaths();

        Assert.assertSame(artifact.descriptor, paths.descriptor);
        Assert.assertSame(artifact.manifest, paths.artifactManifest);
        Assert.assertTrue(paths.encoderPath.endsWith("encoder.onnx"));
        Assert.assertTrue(paths.decoderPath.endsWith("decoder.onnx"));
        Assert.assertTrue(paths.joinerPath.endsWith("joiner.onnx"));
        Assert.assertTrue(paths.tokensPath.endsWith("tokens.txt"));
        Assert.assertTrue(paths.encoderExternalDataPath.endsWith("model.bin"));
        Assert.assertTrue(paths.aiHubIoContract.requiresInt32Input("x_lens"));
    }

    private static ResolvedModelArtifact artifact() {
        ModelArtifactDescriptor descriptor = new ModelArtifactDescriptor(
                "zipformer",
                "aimet-int8-int16-encoder-matmul",
                "zipformer__canonical",
                "manifests/zipformer/qnn-htp.json",
                "onnx-epcontext-external-binary",
                "qnn-htp",
                Set.of("qnnOfficialArm64")
        );
        ModelArtifactManifest manifest = ModelArtifactManifest.fromJson("{"
                + "\"schema_version\":2,"
                + "\"artifact_id\":\"zipformer__canonical\","
                + "\"components\":["
                + component("encoder", "encoder.onnx") + ","
                + component("decoder", "decoder.onnx") + ","
                + component("joiner", "joiner.onnx") + ","
                + component("tokens", "tokens.txt") + ","
                + component("encoder_external_data", "model.bin")
                + "],"
                + "\"runtime_metadata\":{\"io_contract\":{"
                + "\"target_runtime\":\"qnn-htp\","
                + "\"inputs\":[{\"name\":\"x_lens\",\"dtype\":\"int32\","
                + "\"source_dtype\":\"int64\",\"shape\":[1]}],"
                + "\"outputs\":[],\"special_handling\":[\"truncate_64bit_io\"]"
                + "}}}");
        Map<String, File> files = new LinkedHashMap<>();
        for (String role : manifest.components.keySet()) {
            files.put(role, new File("build/test-models/" + role.replace("_external_data", "")
                    + ("tokens".equals(role) ? ".txt" : "encoder_external_data".equals(role) ? ".bin" : ".onnx")));
        }
        files.put("encoder", new File("build/test-models/encoder.onnx"));
        files.put("decoder", new File("build/test-models/decoder.onnx"));
        files.put("joiner", new File("build/test-models/joiner.onnx"));
        files.put("tokens", new File("build/test-models/tokens.txt"));
        files.put("encoder_external_data", new File("build/test-models/model.bin"));
        return new ResolvedModelArtifact(descriptor, manifest, files);
    }

    private static String component(String role, String file) {
        return "{\"role\":\"" + role + "\","
                + "\"file\":\"artifacts/zipformer/" + file + "\","
                + "\"format\":\"onnx\",\"precision\":\"fp32\","
                + "\"quantization_engine\":\"none\",\"quantization_scope\":\"none\","
                + "\"execution_target\":\"cpu\","
                + "\"checksum\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}";
    }
}
