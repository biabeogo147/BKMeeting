package com.navis.bkacs.benchmark;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Validates model semantics outside the measured inference timing window. */
final class BenchmarkQualityValidator implements AutoCloseable {
    static final String ZIPFORMER_CONTRACT = "zipformer-transcript-parity-5-of-5";
    static final String VPCD_CONTRACT = "vpcd-teacher-forced-top1-25-of-25";

    private final OrtEnvironment environment;
    private final String model;
    private final OrtSession decoderSession;
    private final OrtSession joinerSession;
    private int matched;
    private int expected;
    private int fixtures;

    /** Create a model-specific validator and CPU support sessions when required. */
    BenchmarkQualityValidator(
            OrtEnvironment environment,
            BenchmarkManifest manifest,
            Map<String, File> componentFiles
    ) throws Exception {
        this.environment = environment;
        this.model = manifest.model;
        if ("zipformer".equals(model)) {
            OrtSession.SessionOptions options = new OrtSession.SessionOptions();
            options.setIntraOpNumThreads(2);
            options.setInterOpNumThreads(1);
            this.decoderSession = environment.createSession(
                    requireComponent(componentFiles, "decoder").getAbsolutePath(),
                    options
            );
            this.joinerSession = environment.createSession(
                    requireComponent(componentFiles, "joiner").getAbsolutePath(),
                    options
            );
        } else {
            this.decoderSession = null;
            this.joinerSession = null;
        }
    }

    private static File requireComponent(
            Map<String, File> componentFiles,
            String role
    ) {
        File component = componentFiles == null ? null : componentFiles.get(role);
        if (component == null || !component.isFile()) {
            throw new IllegalArgumentException(
                    "Benchmark support component is missing: " + role
            );
        }
        return component;
    }

    /** Compare one model invocation with the fixture's retained expected semantics. */
    void observe(BenchmarkManifest.Fixture fixture, OrtSession.Result result) throws Exception {
        if ("zipformer".equals(model)) {
            List<Integer> actual = decodeZipformer(result);
            Object rawExpected = fixture.expectedOutput.get("token_ids");
            List<?> expectedTokens = rawExpected instanceof List
                    ? (List<?>) rawExpected
                    : Collections.emptyList();
            expected += 1;
            matched += matchesTokenIds(actual, expectedTokens) ? 1 : 0;
        } else {
            OnnxValue output = result.get(0);
            int[] actual = firstFiveTopOne(output.getValue());
            Object rawExpected = fixture.expectedOutput.get("first_five_position_top1_token_ids");
            List<?> expectedTokens = rawExpected instanceof List
                    ? (List<?>) rawExpected
                    : Collections.emptyList();
            expected += 5;
            for (int index = 0; index < actual.length && index < expectedTokens.size(); index++) {
                Object token = expectedTokens.get(index);
                if (token instanceof Number && actual[index] == ((Number) token).intValue()) {
                    matched += 1;
                }
            }
        }
        fixtures += 1;
    }

    /** Build immutable result fields after all five fixtures have been observed. */
    Evidence evidence() {
        int required = "zipformer".equals(model) ? 5 : 25;
        String contract = "zipformer".equals(model) ? ZIPFORMER_CONTRACT : VPCD_CONTRACT;
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("matched", matched);
        details.put("expected", expected);
        details.put("fixtures", fixtures);
        return new Evidence(fixtures == 5 && expected == required && matched == required, contract, details);
    }

    /** Return top-one token IDs for the first five fixed decoder positions. */
    static int[] firstFiveTopOne(Object rawLogits) {
        if (!(rawLogits instanceof float[][][])) {
            throw new IllegalArgumentException("VPCD logits must be float[batch][sequence][vocabulary]");
        }
        float[][][] logits = (float[][][]) rawLogits;
        if (logits.length == 0 || logits[0].length < 5) {
            throw new IllegalArgumentException("VPCD logits must contain at least five decoder positions");
        }
        int[] output = new int[5];
        for (int position = 0; position < output.length; position++) {
            output[position] = argmax(logits[0][position]);
        }
        return output;
    }

    /** Compare emitted integer token IDs with JSON number values. */
    static boolean matchesTokenIds(List<Integer> actual, List<?> expected) {
        if (actual.size() != expected.size()) {
            return false;
        }
        for (int index = 0; index < actual.size(); index++) {
            Object value = expected.get(index);
            if (!(value instanceof Number) || actual.get(index) != ((Number) value).intValue()) {
                return false;
            }
        }
        return true;
    }

    /** Close CPU decoder and joiner support sessions. */
    @Override
    public void close() throws Exception {
        if (decoderSession != null) {
            decoderSession.close();
        }
        if (joinerSession != null) {
            joinerSession.close();
        }
    }

    private List<Integer> decodeZipformer(OrtSession.Result encoderResult) throws Exception {
        Object rawEncoder = encoderResult.get(0).getValue();
        if (!(rawEncoder instanceof float[][][])) {
            throw new IllegalArgumentException("Zipformer encoder output must be float[batch][time][dimension]");
        }
        float[][][] encoded = (float[][][]) rawEncoder;
        int encodedLength = firstInteger(encoderResult.get(1).getValue());
        List<Integer> context = new ArrayList<>();
        context.add(0);
        context.add(0);
        List<Integer> emitted = new ArrayList<>();
        for (int frameIndex = 0; frameIndex < Math.min(encodedLength, encoded[0].length); frameIndex++) {
            for (int symbol = 0; symbol < 100; symbol++) {
                long[][] y = {{context.get(context.size() - 2), context.get(context.size() - 1)}};
                float[] decoderOutput;
                try (OnnxTensor yTensor = OnnxTensor.createTensor(environment, y);
                     OrtSession.Result decoderResult = decoderSession.run(Map.of("y", yTensor))) {
                    decoderOutput = vector(decoderResult.get(0).getValue());
                }
                float[] logits;
                try (OnnxTensor encoderTensor = OnnxTensor.createTensor(
                             environment,
                             new float[][]{encoded[0][frameIndex]});
                     OnnxTensor decoderTensor = OnnxTensor.createTensor(
                             environment,
                             new float[][]{decoderOutput});
                     OrtSession.Result joinerResult = joinerSession.run(Map.of(
                             "encoder_out", encoderTensor,
                             "decoder_out", decoderTensor))) {
                    logits = vector(joinerResult.get(0).getValue());
                }
                int token = argmax(logits);
                if (token == 0) {
                    break;
                }
                emitted.add(token);
                context.add(token);
                if (symbol == 99) {
                    throw new IllegalStateException("Zipformer emitted 100 symbols without blank");
                }
            }
        }
        return emitted;
    }

    private static float[] vector(Object value) {
        if (value instanceof float[]) {
            return (float[]) value;
        }
        if (value instanceof float[][]) {
            return ((float[][]) value)[0];
        }
        if (value instanceof float[][][]) {
            return ((float[][][]) value)[0][0];
        }
        throw new IllegalArgumentException("Expected a floating-point vector output");
    }

    private static int firstInteger(Object value) {
        if (value instanceof int[]) {
            return ((int[]) value)[0];
        }
        if (value instanceof long[]) {
            return Math.toIntExact(((long[]) value)[0]);
        }
        if (value instanceof int[][]) {
            return ((int[][]) value)[0][0];
        }
        if (value instanceof long[][]) {
            return Math.toIntExact(((long[][]) value)[0][0]);
        }
        throw new IllegalArgumentException("Expected an integer encoder output length");
    }

    private static int argmax(float[] values) {
        int best = 0;
        for (int index = 1; index < values.length; index++) {
            if (values[index] > values[best]) {
                best = index;
            }
        }
        return best;
    }

    /** Quality result serialized into each benchmark result record. */
    static final class Evidence {
        final boolean passed;
        final String contract;
        final Map<String, Object> details;

        Evidence(boolean passed, String contract, Map<String, Object> details) {
            this.passed = passed;
            this.contract = contract;
            this.details = details;
        }
    }
}
