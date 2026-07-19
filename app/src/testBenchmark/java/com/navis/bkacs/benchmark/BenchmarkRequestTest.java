package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BenchmarkRequestTest {
    @Test
    public void acceptsLockedBenchmarkContract() {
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

        assertEquals("zipformer", request.model);
        assertEquals(10, request.warmupIterations);
        assertEquals(100, request.measurementIterations);
        assertTrue(request.isCpu());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsChangedIterationContract() {
        BenchmarkRequest.fromJson("{"
                + "\"schema_version\":1,"
                + "\"model\":\"vpcd\","
                + "\"configuration\":\"aimet-int8-int16-encoder-matmul-aihub-qnn-htp\","
                + "\"representation\":\"onnx-epcontext-external-binary\","
                + "\"provider\":\"qnn-htp\","
                + "\"model_repository_directory\":\"model-repository\","
                + "\"fixture_manifest\":\"model-repository/fixtures/vpcd/fixture-manifest.json\","
                + "\"run_index\":1,"
                + "\"warmup_iterations\":5,"
                + "\"measurement_iterations\":100"
                + "}");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsRepresentationThatDoesNotMatchConfiguration() {
        BenchmarkRequest.fromJson("{"
                + "\"schema_version\":1,"
                + "\"model\":\"zipformer\","
                + "\"configuration\":\"fp32-fixed-shape-onnxruntime-cpu\","
                + "\"representation\":\"epcontext\","
                + "\"provider\":\"onnxruntime-cpu\","
                + "\"model_repository_directory\":\"model-repository\","
                + "\"fixture_manifest\":\"model-repository/fixtures/zipformer/fixture-manifest.json\","
                + "\"run_index\":1,"
                + "\"warmup_iterations\":10,"
                + "\"measurement_iterations\":100"
                + "}");
    }
}
