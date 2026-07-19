package com.navis.bkacs.asr.decoder;

import com.navis.bkacs.modelartifact.AiHubIoContract;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;

import org.junit.Assert;
import org.junit.Test;

public class ZipformerEncoderInputPreparerTest {

    @Test
    public void prepare_fixedFrames_padsZerosAndPreservesActualLength() {
        float[][] features = new float[][]{
                new float[]{1.0f, 2.0f, 3.0f},
                new float[]{4.0f, 5.0f, 6.0f}
        };

        ZipformerEncoderInputPreparer.PreparedEncoderInput prepared =
                ZipformerEncoderInputPreparer.prepare(features, 4);

        Assert.assertEquals(1, prepared.encoderInput.length);
        Assert.assertEquals(4, prepared.encoderInput[0].length);
        Assert.assertEquals(3, prepared.encoderInput[0][0].length);
        Assert.assertArrayEquals(features[0], prepared.encoderInput[0][0], 0.0001f);
        Assert.assertArrayEquals(features[1], prepared.encoderInput[0][1], 0.0001f);
        Assert.assertArrayEquals(new float[]{0.0f, 0.0f, 0.0f}, prepared.encoderInput[0][2], 0.0001f);
        Assert.assertArrayEquals(new float[]{0.0f, 0.0f, 0.0f}, prepared.encoderInput[0][3], 0.0001f);
        Assert.assertArrayEquals(new long[]{2L}, prepared.xLens);
    }

    @Test
    public void prepare_dynamicShape_keepsOriginalFrameCount() {
        float[][] features = new float[][]{
                new float[]{1.0f, 2.0f},
                new float[]{3.0f, 4.0f},
                new float[]{5.0f, 6.0f}
        };

        ZipformerEncoderInputPreparer.PreparedEncoderInput prepared =
                ZipformerEncoderInputPreparer.prepare(features, -1);

        Assert.assertEquals(1, prepared.encoderInput.length);
        Assert.assertEquals(3, prepared.encoderInput[0].length);
        Assert.assertEquals(2, prepared.encoderInput[0][0].length);
        Assert.assertArrayEquals(features[0], prepared.encoderInput[0][0], 0.0001f);
        Assert.assertArrayEquals(features[1], prepared.encoderInput[0][1], 0.0001f);
        Assert.assertArrayEquals(features[2], prepared.encoderInput[0][2], 0.0001f);
        Assert.assertArrayEquals(new long[]{3L}, prepared.xLens);
    }

    @Test
    public void prepare_precompiledIoContractDowncastsXLensToInt32TensorData() {
        float[][] features = new float[][]{
                new float[]{1.0f, 2.0f},
                new float[]{3.0f, 4.0f},
        };

        ZipformerEncoderInputPreparer.PreparedEncoderInput prepared =
                ZipformerEncoderInputPreparer.prepare(
                        features,
                        4,
                        AiHubIoContract.fromJson("{"
                                + "\"inputs\":[{\"name\":\"x_lens\",\"dtype\":\"int32\",\"source_dtype\":\"int64\"}]"
                                + "}")
                );

        Assert.assertArrayEquals(new long[]{2L}, prepared.xLens);
        Assert.assertTrue(prepared.xLensTensorData instanceof int[]);
        Assert.assertArrayEquals(new int[]{2}, (int[]) prepared.xLensTensorData);
    }

    @Test
    public void prepare_fixedFrames_rejectsOversizedInput() {
        float[][] features = new float[][]{
                new float[]{1.0f},
                new float[]{2.0f},
                new float[]{3.0f}
        };

        IllegalArgumentException error = Assert.assertThrows(
                IllegalArgumentException.class,
                () -> ZipformerEncoderInputPreparer.prepare(features, 2)
        );

        Assert.assertTrue(error.getMessage().contains("fixed encoder frame shape"));
    }

    @Test
    public void resolveFixedEncoderFrames_readsCanonicalRuntimeMetadata() {
        ModelArtifactManifest manifest = manifestWithRuntimeMetadata(
                "\"fixed_encoder_frames\":2009"
        );

        Assert.assertEquals(2009, ZipformerEncoderInputPreparer.resolveFixedEncoderFrames(manifest));
    }

    @Test
    public void resolveFixedEncoderFrames_missingRuntimeMetadataReturnsDynamicSentinel() {
        ModelArtifactManifest manifest = manifestWithRuntimeMetadata("");

        Assert.assertEquals(-1, ZipformerEncoderInputPreparer.resolveFixedEncoderFrames(manifest));
    }

    private static ModelArtifactManifest manifestWithRuntimeMetadata(String metadata) {
        return ModelArtifactManifest.fromJson("{"
                + "\"schema_version\":2,"
                + "\"artifact_id\":\"zipformer__canonical\","
                + "\"components\":[{"
                + "\"role\":\"encoder\","
                + "\"file\":\"artifacts/zipformer/encoder.onnx\","
                + "\"format\":\"onnx\",\"precision\":\"fp32\","
                + "\"quantization_engine\":\"none\",\"quantization_scope\":\"none\","
                + "\"execution_target\":\"cpu\","
                + "\"checksum\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\""
                + "}],\"runtime_metadata\":{" + metadata + "}}");
    }
}
