package com.navis.bkacs.postprocess.storage;

import com.navis.bkacs.modelartifact.ModelArtifactDescriptor;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;
import com.navis.bkacs.modelartifact.ResolvedModelArtifact;
import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class PunctuationModelPathResolverTest {
    @Test
    public void resolvesCanonicalVpcdRolesAndIoContract() throws Exception {
        ResolvedModelArtifact artifact = artifact();
        PunctuationModelPathResolver resolver = new PunctuationModelPathResolver(
                new PostProcessConfig.ModelConfig("vpcd"),
                model -> artifact
        );

        PunctuationModelPathResolver.ResolvedModelPaths paths =
                resolver.resolveModelPaths();

        Assert.assertSame(artifact.descriptor, paths.descriptor);
        Assert.assertSame(artifact.manifest, paths.artifactManifest);
        Assert.assertTrue(paths.modelPath.endsWith("model.onnx"));
        Assert.assertTrue(paths.modelExternalDataPath.endsWith("model.bin"));
        Assert.assertTrue(paths.tokenizerEncodePath.endsWith("tokenizer.encode.onnx"));
        Assert.assertTrue(paths.tokenizerDecodePath.endsWith("tokenizer.decode.onnx"));
        Assert.assertTrue(paths.aiHubIoContract.requiresInt32Input("input_ids"));
    }

    private static ResolvedModelArtifact artifact() {
        ModelArtifactDescriptor descriptor = new ModelArtifactDescriptor(
                "vpcd",
                "aimet-int8-int16-encoder-matmul",
                "vpcd__canonical",
                "manifests/vpcd/qnn-htp.json",
                "onnx-epcontext-external-binary",
                "qnn-htp",
                Set.of("qnnOfficialArm64")
        );
        ModelArtifactManifest manifest = ModelArtifactManifest.fromJson("{"
                + "\"schema_version\":2,\"artifact_id\":\"vpcd__canonical\","
                + "\"components\":["
                + component("model", "model.onnx") + ","
                + component("model_external_data", "model.bin") + ","
                + component("tokenizer_encode", "tokenizer.encode.onnx") + ","
                + component("tokenizer_decode", "tokenizer.decode.onnx") + ","
                + component("tokenizer_to_model_id_map", "to.json") + ","
                + component("model_to_tokenizer_id_map", "from.json")
                + "],\"runtime_metadata\":{\"io_contract\":{"
                + "\"target_runtime\":\"qnn-htp\","
                + "\"inputs\":[{\"name\":\"input_ids\",\"dtype\":\"int32\","
                + "\"source_dtype\":\"int64\",\"shape\":[1,384]}],"
                + "\"outputs\":[],\"special_handling\":[\"truncate_64bit_io\"]"
                + "}}}");
        Map<String, File> files = new LinkedHashMap<>();
        files.put("model", new File("build/test-models/model.onnx"));
        files.put("model_external_data", new File("build/test-models/model.bin"));
        files.put("tokenizer_encode", new File("build/test-models/tokenizer.encode.onnx"));
        files.put("tokenizer_decode", new File("build/test-models/tokenizer.decode.onnx"));
        files.put("tokenizer_to_model_id_map", new File("build/test-models/to.json"));
        files.put("model_to_tokenizer_id_map", new File("build/test-models/from.json"));
        return new ResolvedModelArtifact(descriptor, manifest, files);
    }

    private static String component(String role, String file) {
        return "{\"role\":\"" + role + "\","
                + "\"file\":\"artifacts/vpcd/" + file + "\","
                + "\"format\":\"onnx\",\"precision\":\"fp32\","
                + "\"quantization_engine\":\"none\",\"quantization_scope\":\"none\","
                + "\"execution_target\":\"cpu\","
                + "\"checksum\":\"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb\"}";
    }
}
