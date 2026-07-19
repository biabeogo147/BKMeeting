package com.navis.bkacs.postprocess.tokenizer;

import com.navis.bkacs.modelartifact.ModelArtifactManifest;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class OrtPunctuationTokenizerTest {
    @Test
    public void encode_emptyInput_returnsEos() {
        OrtPunctuationTokenizer tokenizer = new OrtPunctuationTokenizer(
                manifest(),
                new int[]{0, 11, 13},
                new int[]{0, 1, 2},
                new FakeSessionRunner(new int[0], "")
        );

        long[] encoded = tokenizer.encode("   ", 8);

        Assert.assertArrayEquals(new long[]{2}, encoded);
    }

    @Test
    public void encode_mapsTokenizerIdsAndForcesEosWhenTruncated() {
        OrtPunctuationTokenizer tokenizer = new OrtPunctuationTokenizer(
                manifest(),
                new int[]{7, 11, 13, 17, 19, 23},
                new int[]{0, 1, 2},
                new FakeSessionRunner(new int[]{1, 4, 5, 2}, "")
        );

        long[] encoded = tokenizer.encode("xin chao", 3);

        Assert.assertArrayEquals(new long[]{11, 19, 2}, encoded);
    }

    @Test
    public void encode_outOfRangeTokenizerIds_fallsBackToUnknownModelId() {
        OrtPunctuationTokenizer tokenizer = new OrtPunctuationTokenizer(
                manifest(),
                new int[]{7, 11, 13},
                new int[]{0, 1, 2},
                new FakeSessionRunner(new int[]{9}, "")
        );

        long[] encoded = tokenizer.encode("xin", 8);

        Assert.assertArrayEquals(new long[]{3}, encoded);
    }

    @Test
    public void encode_lowercasesInputWhenBundleRequestsIt() {
        FakeSessionRunner runner = new FakeSessionRunner(new int[]{1, 2}, "");
        OrtPunctuationTokenizer tokenizer = new OrtPunctuationTokenizer(
                manifest("lower"),
                new int[]{7, 11, 13},
                new int[]{0, 1, 2},
                runner
        );

        tokenizer.encode("CHAO CAC BAN", 8);

        Assert.assertEquals("chao cac ban", runner.lastEncodeText);
    }

    @Test
    public void decode_mapsModelIdsBackToTokenizerIds() {
        int[] modelToTokenizer = new int[32];
        Arrays.fill(modelToTokenizer, 3);
        modelToTokenizer[2] = 2;
        modelToTokenizer[11] = 1;
        modelToTokenizer[19] = 4;

        FakeSessionRunner runner = new FakeSessionRunner(new int[0], " xin chao ");
        OrtPunctuationTokenizer tokenizer = new OrtPunctuationTokenizer(
                manifest(),
                new int[]{7, 11, 13, 17, 19, 23},
                modelToTokenizer,
                runner
        );

        String decoded = tokenizer.decode(Arrays.asList(11, 19, 2));

        Assert.assertArrayEquals(new long[]{1, 4, 2}, runner.lastDecodeIds);
        Assert.assertEquals("xin chao", decoded);
    }

    @Test
    public void decode_emptyInput_returnsEmptyString() {
        OrtPunctuationTokenizer tokenizer = new OrtPunctuationTokenizer(
                manifest(),
                new int[]{7, 11, 13},
                new int[]{0, 1, 2},
                new FakeSessionRunner(new int[0], "")
        );

        Assert.assertEquals("", tokenizer.decode(Collections.emptyList()));
    }

    private static ModelArtifactManifest manifest() {
        return manifest(null);
    }

    private static ModelArtifactManifest manifest(String inputTextCase) {
        String textCase = inputTextCase == null ? "lower" : inputTextCase;
        return ModelArtifactManifest.fromJson("{"
                + "\"schema_version\":2,\"artifact_id\":\"vpcd__canonical\","
                + "\"components\":[{"
                + "\"role\":\"model\",\"file\":\"artifacts/vpcd/model.onnx\","
                + "\"format\":\"onnx\",\"precision\":\"fp32\","
                + "\"quantization_engine\":\"none\",\"quantization_scope\":\"none\","
                + "\"execution_target\":\"cpu\","
                + "\"checksum\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\""
                + "}],\"runtime_metadata\":{"
                + "\"pad_token_id\":1,\"eos_token_id\":2,"
                + "\"decoder_start_token_id\":2,\"max_source_length\":4,"
                + "\"input_text_case\":\"" + textCase + "\""
                + "}}");
    }

    private static final class FakeSessionRunner implements OrtPunctuationTokenizer.SessionRunner {
        private final int[] encodeIds;
        private final String decodeText;
        private long[] lastDecodeIds = new long[0];
        private String lastEncodeText = "";

        private FakeSessionRunner(int[] encodeIds, String decodeText) {
            this.encodeIds = encodeIds;
            this.decodeText = decodeText;
        }

        @Override
        public int[] encode(String text) {
            lastEncodeText = text;
            return encodeIds;
        }

        @Override
        public String decode(long[] tokenizerIds) {
            lastDecodeIds = tokenizerIds;
            return decodeText;
        }
    }
}
