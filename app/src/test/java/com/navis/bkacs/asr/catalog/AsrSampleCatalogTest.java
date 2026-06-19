package com.navis.bkacs.asr.catalog;

import com.navis.bkacs.modelbundle.ModelBundleManifest;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class AsrSampleCatalogTest {
    @Test
    public void fromBundleFixtures_buildsNormalizedAssetPathsAndShortLabels() throws Exception {
        ModelBundleManifest manifest = ModelBundleManifest.fromJson("{\n"
                + "  \"bundle_version\": 1,\n"
                + "  \"project\": \"zipformer\",\n"
                + "  \"model_family\": \"zipformer-rnnt\",\n"
                + "  \"model_name\": \"zipformer/fp32\",\n"
                + "  \"model_variant\": \"fp32\",\n"
                + "  \"asset_namespace\": \"models/asr/zipformer/fp32\",\n"
                + "  \"runtime_kind\": \"rnnt_greedy\",\n"
                + "  \"artifacts\": {\n"
                + "    \"encoder\": \"encoder.onnx\",\n"
                + "    \"decoder\": \"decoder.onnx\",\n"
                + "    \"joiner\": \"joiner.onnx\",\n"
                + "    \"tokens\": \"tokens.txt\"\n"
                + "  },\n"
                + "  \"fixtures\": {\n"
                + "    \"sample_manifest\": \"sample_manifest.jsonl\",\n"
                + "    \"expected_outputs\": \"expected_outputs.jsonl\"\n"
                + "  },\n"
                + "  \"metadata\": {}\n"
                + "}");

        List<AsrSampleCatalog.SampleOption> options = AsrSampleCatalog.fromBundleFixtures(
                manifest,
                List.of(
                        "{\"sample_id\":\"sample-1\",\"audio_path\":\"assets/speech/sample-1.mp3\"}",
                        "{\"sample_id\":\"sample-2\",\"audio_path\":\"assets/speech/sample-2.wav\"}"
                ),
                List.of(
                        "{\"sample_id\":\"sample-1\",\"audio_path\":\"assets/speech/sample-1.mp3\",\"text\":\"▁CHÀO▁CÁC▁BẠN▁HÔM▁NAY▁CHÚNG▁TA▁CÙNG▁NHAU\"}",
                        "{\"sample_id\":\"sample-2\",\"audio_path\":\"assets/speech/sample-2.wav\",\"text\":\"▁THEO▁BÀ▁ĐÂY▁LÀ▁MỘT▁SỰ▁THẬT\"}"
                )
        );

        Assert.assertEquals(2, options.size());
        Assert.assertEquals("sample-1", options.get(0).sampleId);
        Assert.assertEquals("speech/sample-1.mp3", options.get(0).assetPath);
        Assert.assertEquals("S01 - CHÀO CÁC BẠN HÔM NAY...", options.get(0).displayLabel);
        Assert.assertEquals("sample-2", options.get(1).sampleId);
        Assert.assertEquals("speech/sample-2.wav", options.get(1).assetPath);
        Assert.assertEquals("S02 - THEO BÀ ĐÂY LÀ MỘT...", options.get(1).displayLabel);
    }
}
