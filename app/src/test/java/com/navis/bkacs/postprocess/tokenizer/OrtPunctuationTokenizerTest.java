package com.navis.bkacs.postprocess.tokenizer;

import com.google.gson.JsonObject;
import com.navis.bkacs.modelbundle.ModelBundleManifest;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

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

    private static ModelBundleManifest manifest() {
        return manifest(null);
    }

    private static ModelBundleManifest manifest(String inputTextCase) {
        JsonObject metadata = new JsonObject();
        metadata.addProperty("pad_token_id", 1);
        metadata.addProperty("eos_token_id", 2);
        metadata.addProperty("decoder_start_token_id", 2);
        metadata.addProperty("max_source_length", 4);
        if (inputTextCase != null) {
            metadata.addProperty("input_text_case", inputTextCase);
        }

        Map<String, String> artifacts = new LinkedHashMap<>();
        artifacts.put("model", "model.mobile.onnx");
        artifacts.put("tokenizer_encode", "tokenizer.encode.onnx");
        artifacts.put("tokenizer_decode", "tokenizer.decode.onnx");
        artifacts.put("tokenizer_to_model_id_map", "tokenizer.to_model_id_map.json");
        artifacts.put("model_to_tokenizer_id_map", "tokenizer.from_model_id_map.json");

        return new ModelBundleManifest(
                1,
                "vpcd",
                "bartpho-seq2seq",
                "tourmii/vietnamese-punc-cap-denorm-v1",
                "vpcd_balanced",
                "models/punctuation/vpcd/vpcd_balanced",
                "text_seq2seq",
                artifacts,
                new LinkedHashMap<>(),
                metadata
        );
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
