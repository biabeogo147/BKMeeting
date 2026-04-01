package com.navis.bkacs.postprocess.bundle;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class PunctuationBundleManifest {
    public final String modelFile;
    public final String tokenizerEncodeFile;
    public final String tokenizerDecodeFile;
    public final String tokenizerToModelIdMapFile;
    public final String modelToTokenizerIdMapFile;
    public final int padTokenId;
    public final int eosTokenId;
    public final int decoderStartTokenId;
    public final int maxSourceLength;

    public PunctuationBundleManifest(
            String modelFile,
            String tokenizerEncodeFile,
            String tokenizerDecodeFile,
            String tokenizerToModelIdMapFile,
            String modelToTokenizerIdMapFile,
            int padTokenId,
            int eosTokenId,
            int decoderStartTokenId,
            int maxSourceLength
    ) {
        this.modelFile = modelFile;
        this.tokenizerEncodeFile = tokenizerEncodeFile;
        this.tokenizerDecodeFile = tokenizerDecodeFile;
        this.tokenizerToModelIdMapFile = tokenizerToModelIdMapFile;
        this.modelToTokenizerIdMapFile = modelToTokenizerIdMapFile;
        this.padTokenId = padTokenId;
        this.eosTokenId = eosTokenId;
        this.decoderStartTokenId = decoderStartTokenId;
        this.maxSourceLength = maxSourceLength;
    }

    public static PunctuationBundleManifest fromJson(String json) throws Exception {
        JSONObject payload = new JSONObject(json);
        return new PunctuationBundleManifest(
                payload.optString("model_file", ""),
                payload.optString("tokenizer_encode_file", ""),
                payload.optString("tokenizer_decode_file", ""),
                payload.optString("tokenizer_to_model_id_map_file", ""),
                payload.optString("model_to_tokenizer_id_map_file", ""),
                payload.optInt("pad_token_id", 1),
                payload.optInt("eos_token_id", 2),
                payload.optInt("decoder_start_token_id", 2),
                payload.optInt("max_source_length", 1024)
        );
    }

    public static PunctuationBundleManifest fromPath(String manifestPath) throws Exception {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(manifestPath), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return fromJson(builder.toString());
    }
}
