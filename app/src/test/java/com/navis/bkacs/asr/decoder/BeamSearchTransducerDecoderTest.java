package com.navis.bkacs.asr.decoder;

import com.navis.bkacs.modelartifact.AiHubIoContract;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Unit tests for BeamSearchTransducerDecoder.
 * Tests beam search logic, hypothesis management, and result structures.
 * Note: Full integration tests with ONNX sessions require complex mocking
 * and are documented but commented out below.
 */
public class BeamSearchTransducerDecoderTest {

    // ==================== Tests for BeamHypothesis ====================

    @Test
    public void beamHypothesis_defaultState_empty() {
        BeamSearchTransducerDecoder.BeamHypothesis hypothesis = new BeamSearchTransducerDecoder.BeamHypothesis();

        Assert.assertTrue(hypothesis.tokens.isEmpty());
        Assert.assertEquals(0.0f, hypothesis.score, 0.001f);
        Assert.assertEquals(0.0f, hypothesis.blankScore, 0.001f);
        Assert.assertTrue(hypothesis.tokenTimeSteps.isEmpty());
    }

    @Test
    public void beamHypothesis_addToken_incrementsScore() {
        BeamSearchTransducerDecoder.BeamHypothesis hypothesis = new BeamSearchTransducerDecoder.BeamHypothesis();

        hypothesis.addToken(5, -0.5f, 3);

        Assert.assertEquals(1, hypothesis.tokens.size());
        Assert.assertEquals(5, (int) hypothesis.tokens.get(0));
        Assert.assertEquals(-0.5f, hypothesis.score, 0.001f);
        Assert.assertEquals(3, (int) hypothesis.tokenTimeSteps.get(0));
    }

    @Test
    public void beamHypothesis_addToken_multipleAccumulates() {
        BeamSearchTransducerDecoder.BeamHypothesis hypothesis = new BeamSearchTransducerDecoder.BeamHypothesis();

        hypothesis.addToken(1, -0.1f, 0);
        hypothesis.addToken(2, -0.2f, 1);
        hypothesis.addToken(3, -0.3f, 2);

        Assert.assertEquals(3, hypothesis.tokens.size());
        Assert.assertEquals(-0.6f, hypothesis.score, 0.001f);
        Assert.assertEquals(Arrays.asList(0, 1, 2), hypothesis.tokenTimeSteps);
    }

    @Test
    public void beamHypothesis_getTotalScore_includesBlankScore() {
        BeamSearchTransducerDecoder.BeamHypothesis hypothesis = new BeamSearchTransducerDecoder.BeamHypothesis();

        hypothesis.score = -1.0f;
        hypothesis.blankScore = -0.5f;

        Assert.assertEquals(-1.5f, hypothesis.getTotalScore(), 0.001f);
    }

    @Test
    public void beamHypothesis_copy_createsIndependentCopy() {
        BeamSearchTransducerDecoder.BeamHypothesis original = new BeamSearchTransducerDecoder.BeamHypothesis();
        original.addToken(5, -0.5f, 2);
        original.blankScore = -0.3f;

        BeamSearchTransducerDecoder.BeamHypothesis copy = original.copy();

        // Verify copy has same values
        Assert.assertEquals(original.tokens, copy.tokens);
        Assert.assertEquals(original.score, copy.score, 0.001f);
        Assert.assertEquals(original.blankScore, copy.blankScore, 0.001f);
        Assert.assertEquals(original.tokenTimeSteps, copy.tokenTimeSteps);

        // Verify copy is independent
        copy.addToken(6, -0.2f, 3);
        Assert.assertEquals(1, original.tokens.size());
        Assert.assertEquals(2, copy.tokens.size());
    }

    // ==================== Tests for DecodeResult ====================

    @Test
    public void decodeResult_constructor_nullTokens_becomesEmpty() {
        BeamSearchTransducerDecoder.DecodeResult result = new BeamSearchTransducerDecoder.DecodeResult(null, null, 5, -1.0f);

        Assert.assertTrue(result.tokenIds.isEmpty());
        Assert.assertEquals(5, result.timeSteps);
        Assert.assertEquals(-1.0f, result.score, 0.001f);
    }

    @Test
    public void decodeResult_constructor_preservesTokens() {
        List<Integer> tokens = Arrays.asList(1, 2, 3, 4, 5);
        BeamSearchTransducerDecoder.DecodeResult result = new BeamSearchTransducerDecoder.DecodeResult(tokens, Collections.emptyList(), 10, -2.5f);

        Assert.assertEquals(tokens, result.tokenIds);
        Assert.assertEquals(10, result.timeSteps);
        Assert.assertEquals(-2.5f, result.score, 0.001f);
    }

    @Test
    public void extractEncoderFrames_reshapesFlatPrecompiledOutputUsingIoContract() throws Exception {
        Object normalized = invokeExtractEncoderFrames(
                new float[]{1f, 2f, 3f, 4f, 5f, 6f},
                new long[]{6},
                AiHubIoContract.fromJson("{"
                        + "\"outputs\":[{\"name\":\"output_0\",\"shape\":[1,3,2]}]"
                        + "}")
        );

        Assert.assertEquals(3, readOutputLen(normalized));
        Assert.assertArrayEquals(new float[]{1f, 2f}, readFrames(normalized)[0], 0.0001f);
        Assert.assertArrayEquals(new float[]{3f, 4f}, readFrames(normalized)[1], 0.0001f);
        Assert.assertArrayEquals(new float[]{5f, 6f}, readFrames(normalized)[2], 0.0001f);
    }

    @Test
    public void extractEncoderFrames_keepsRankThreeOutputUntouched() throws Exception {
        Object normalized = invokeExtractEncoderFrames(
                new float[][][]{{{1f, 2f}, {3f, 4f}}},
                new long[]{1, 2, 2},
                AiHubIoContract.none()
        );

        Assert.assertEquals(2, readOutputLen(normalized));
        Assert.assertArrayEquals(new float[]{1f, 2f}, readFrames(normalized)[0], 0.0001f);
        Assert.assertArrayEquals(new float[]{3f, 4f}, readFrames(normalized)[1], 0.0001f);
    }

    @Test
    public void resolveEncoderOutputLen_prefersRuntimeLengthOverPaddedShape() throws Exception {
        int resolved = invokeResolveActiveEncoderOutputLen(
                true,
                501,
                501,
                new long[]{251},
                new long[]{1}
        );

        Assert.assertEquals(251, resolved);
    }

    @Test
    public void resolveEncoderOutputLen_whenEncoderLengthDisabled_usesFallbackLength() throws Exception {
        int resolved = invokeResolveActiveEncoderOutputLen(
                false,
                501,
                501,
                new long[]{251},
                new long[]{1}
        );

        Assert.assertEquals(501, resolved);
    }

    @Test
    public void extractEncoderOutputLength_supportsIntAndLongVectors() throws Exception {
        Assert.assertEquals(251, invokeExtractEncoderOutputLength(new long[]{251}, new long[]{1}));
        Assert.assertEquals(251, invokeExtractEncoderOutputLength(new int[]{251}, new long[]{1}));
        Assert.assertEquals(-1, invokeExtractEncoderOutputLength(null, new long[0]));
    }

    @Test
    public void decodeCheckpoint_copiesBeamsIndependently() {
        BeamSearchTransducerDecoder.BeamHypothesis hypothesis = new BeamSearchTransducerDecoder.BeamHypothesis();
        hypothesis.addToken(7, -0.5f, 3);

        BeamSearchTransducerDecoder.DecodeCheckpoint checkpoint =
                new BeamSearchTransducerDecoder.DecodeCheckpoint(12, Collections.singletonList(hypothesis));

        hypothesis.addToken(8, -0.2f, 4);

        List<BeamSearchTransducerDecoder.BeamHypothesis> firstCopy = checkpoint.copyBeams();
        Assert.assertEquals(Arrays.asList(7), firstCopy.get(0).tokens);
        Assert.assertEquals(Arrays.asList(3), firstCopy.get(0).tokenTimeSteps);

        firstCopy.get(0).addToken(9, -0.1f, 5);
        List<BeamSearchTransducerDecoder.BeamHypothesis> secondCopy = checkpoint.copyBeams();
        Assert.assertEquals(Arrays.asList(7), secondCopy.get(0).tokens);
        Assert.assertEquals(Arrays.asList(3), secondCopy.get(0).tokenTimeSteps);
    }

    @Test
    public void computeResumeStep_appliesOverlapWithoutGoingNegative() throws Exception {
        Assert.assertEquals(80, invokeComputeResumeStep(96, 16));
        Assert.assertEquals(10, invokeComputeResumeStep(10, 0));
        Assert.assertEquals(0, invokeComputeResumeStep(8, 16));
    }

    @Test
    public void resolveActiveBeamSize_greedyForcesSingleBeam() throws Exception {
        Assert.assertEquals(
                1,
                invokeResolveActiveBeamSize("GREEDY", 4, 5)
        );
        Assert.assertEquals(
                3,
                invokeResolveActiveBeamSize("BEAM", 3, 5)
        );
        Assert.assertEquals(
                5,
                invokeResolveActiveBeamSize("BEAM", 0, 5)
        );
    }

    @Test
    public void buildDecoderCacheKey_usesLastTwoTokensOnly() throws Exception {
        Assert.assertEquals("0:0", invokeBuildDecoderCacheKey(Collections.emptyList()));
        Assert.assertEquals("0:7", invokeBuildDecoderCacheKey(Collections.singletonList(7)));
        Assert.assertEquals("8:9", invokeBuildDecoderCacheKey(Arrays.asList(1, 8, 9)));
    }

    // ==================== Tests for Internal Helper Methods ====================
    // Note: The following tests use reflection to test private methods.
    // In production, consider making these package-private or using a test-friendly design.

    /*
    The methods getTopTokens() and pruneBeams() are private.
    To fully test them, we have these options:
    1. Make them package-private (remove private modifier)
    2. Use reflection to access them
    3. Test them indirectly through public methods

    For now, we document their expected behavior:

    getTopTokens(logProbs, k):
    - Returns top k tokens by score (descending)
    - Handles k > vocab size gracefully
    - Returns correct token IDs and scores

    pruneBeams(allBeams, keepSize):
    - Sorts beams by total score descending
    - Returns at most keepSize beams
    - Preserves beam order (best first)
    */

    // ==================== Integration Tests (Commented) ====================
    // These tests require mocking OrtEnvironment, OrtSession, and OnnxTensor
    // which is complex due to native dependencies.

    /*
    @Test
    public void encodeFeatures_flattensAndRunsEncoder() throws OrtException {
        // Mock OrtEnvironment, OrtSession, OnnxTensor
        // Verify features are flattened to [batch=1, time, mel_bins]
        // Verify encoder session is called with correct inputs
    }

    @Test
    public void decodeStep_advancesTimeStep() throws OrtException {
        // After encodeFeatures, decodeStep should advance currentTimeStep
        // Should return true while steps remain, false when done
    }

    @Test
    public void blankToken_keepsBeamAndAdvances() throws OrtException {
        // When top token is BLANK (id=0), same beam continues
        // blankScore should accumulate
    }

    @Test
    public void nonBlank_expandsHypothesis() throws OrtException {
        // When non-blank token is predicted, new beam created
        // Token added to new beam, score updated
    }

    @Test
    public void getPartialResult_returnsBestBeam() {
        // Should return tokens from highest scoring beam
        // Should include current timestep and score
    }

    @Test
    public void finalizeDecode_returnsBestBeam() {
        // Should return tokens from highest scoring beam
        // Similar to getPartialResult but at final state
    }

    @Test
    public void reset_clearsState() {
        // After reset(), encoderOutput should be null
        // currentTimeStep should be 0
        // beams should be reinitialized with single empty hypothesis
    }
    */

    // ==================== Constructor and Reset Tests ====================

    @Test
    public void constructor_defaultBeamSize() {
        // Note: This test would require mocking OrtEnvironment and OrtSession
        // Beam size defaults to 5 when 0 or negative passed
        // ioSpec provides input/output names for encoder/decoder/joiner
    }

    @Test
    public void reset_initializesSingleBeam() {
        // After reset(), there should be exactly one beam hypothesis
        // That hypothesis should be empty (no tokens)
    }

    private static Object invokeExtractEncoderFrames(Object rawValue,
                                                     long[] rawShape,
                                                     AiHubIoContract ioContract) throws Exception {
        Method method = BeamSearchTransducerDecoder.class.getDeclaredMethod(
                "extractEncoderFrames",
                Object.class,
                long[].class,
                AiHubIoContract.class
        );
        method.setAccessible(true);
        return method.invoke(null, rawValue, rawShape, ioContract);
    }

    private static int invokeResolveActiveEncoderOutputLen(boolean useEncoderOutputLength,
                                                           int fallbackLen,
                                                           int availableFrames,
                                                           Object rawLengthValue,
                                                           long[] rawLengthShape) throws Exception {
        Method method = BeamSearchTransducerDecoder.class.getDeclaredMethod(
                "resolveActiveEncoderOutputLen",
                boolean.class,
                int.class,
                int.class,
                Object.class,
                long[].class
        );
        method.setAccessible(true);
        return (int) method.invoke(null, useEncoderOutputLength, fallbackLen, availableFrames, rawLengthValue, rawLengthShape);
    }

    private static int invokeExtractEncoderOutputLength(Object rawLengthValue,
                                                        long[] rawLengthShape) throws Exception {
        Method method = BeamSearchTransducerDecoder.class.getDeclaredMethod(
                "extractEncoderOutputLength",
                Object.class,
                long[].class
        );
        method.setAccessible(true);
        return (int) method.invoke(null, rawLengthValue, rawLengthShape);
    }

    private static int invokeComputeResumeStep(int lastDecodedTimeStep,
                                               int overlapSteps) throws Exception {
        Method method = BeamSearchTransducerDecoder.class.getDeclaredMethod(
                "computeResumeStep",
                int.class,
                int.class
        );
        method.setAccessible(true);
        return (int) method.invoke(null, lastDecodedTimeStep, overlapSteps);
    }

    private static int invokeResolveActiveBeamSize(String modeName,
                                                   int requestedBeamSize,
                                                   int defaultBeamSize) throws Exception {
        Class<?> partialDecodeModeClass = Class.forName("com.navis.bkacs.asr.api.AsrConfig$InferenceConfig$PartialDecodeMode");
        Object mode = Enum.valueOf((Class<Enum>) partialDecodeModeClass.asSubclass(Enum.class), modeName);
        Method method = BeamSearchTransducerDecoder.class.getDeclaredMethod(
                "resolveActiveBeamSize",
                partialDecodeModeClass,
                int.class,
                int.class
        );
        method.setAccessible(true);
        return (int) method.invoke(null, mode, requestedBeamSize, defaultBeamSize);
    }

    private static String invokeBuildDecoderCacheKey(List<Integer> tokens) throws Exception {
        Method method = BeamSearchTransducerDecoder.class.getDeclaredMethod(
                "buildDecoderCacheKey",
                List.class
        );
        method.setAccessible(true);
        return (String) method.invoke(null, tokens);
    }

    private static float[][] readFrames(Object normalized) throws Exception {
        Field field = normalized.getClass().getDeclaredField("frames");
        field.setAccessible(true);
        return (float[][]) field.get(normalized);
    }

    private static int readOutputLen(Object normalized) throws Exception {
        Field field = normalized.getClass().getDeclaredField("outputLen");
        field.setAccessible(true);
        return field.getInt(normalized);
    }
}
