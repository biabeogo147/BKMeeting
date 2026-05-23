package com.navis.bkacs.asr.decoder;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.asr.model.OnnxModelInspector;
import com.navis.bkacs.modelbundle.AiHubIoContract;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * Beam search decoder for transducer ASR models.
 * Runs encoder, decoder, and joiner ONNX sessions with beam search.
 */
public class BeamSearchTransducerDecoder {
    private static final int BLANK_TOKEN_ID = 0;
    private static final int BEAM_SIZE_DEFAULT = 5;
    private static final int CHECKPOINT_STRIDE = 8;
    
    private final OrtEnvironment environment;
    private final OrtSession encoderSession;
    private final OrtSession decoderSession;
    private final OrtSession joinerSession;
    private final OnnxModelInspector.ModelIoSpec ioSpec;
    private final int beamSize;
    private final int fixedEncoderFrames;
    private final AiHubIoContract encoderIoContract;
    private final boolean enablePhase1ValidOutputLength;
    private final List<DecodeCheckpoint> checkpoints = new ArrayList<>();
    private final Map<String, float[][]> decoderOutputCache = new HashMap<>();
    
    private float[][] encoderOutput; // [time][encoderDim]
    private int encoderOutputLen;
    private List<BeamHypothesis> beams;
    private int currentTimeStep;
    private int activeBeamSize;
    private boolean decoderCacheEnabled;
    private int lastEncoderInputFrames;
    private int lastValidEncoderSteps;
    private int lastDecodeSteps;
    private int lastDecoderSessionRuns;
    private int lastJoinerSessionRuns;
    
    public BeamSearchTransducerDecoder(
            OrtEnvironment environment,
            OrtSession encoderSession,
            OrtSession decoderSession,
            OrtSession joinerSession,
            OnnxModelInspector.ModelIoSpec ioSpec,
            int beamSize,
            int fixedEncoderFrames,
            AiHubIoContract encoderIoContract,
            boolean enablePhase1ValidOutputLength) throws OrtException {
        this.environment = environment;
        this.encoderSession = encoderSession;
        this.decoderSession = decoderSession;
        this.joinerSession = joinerSession;
        this.ioSpec = ioSpec;
        this.beamSize = beamSize > 0 ? beamSize : BEAM_SIZE_DEFAULT;
        this.fixedEncoderFrames = fixedEncoderFrames;
        this.encoderIoContract = encoderIoContract == null ? AiHubIoContract.none() : encoderIoContract;
        this.enablePhase1ValidOutputLength = enablePhase1ValidOutputLength;
        reset();
    }
    
    /**
     * Run encoder on features and prepare for decoding.
     */
    public void encodeFeatures(float[][] features) throws OrtException {
        resetLastPerfCounters();
        if (features == null || features.length == 0) {
            this.encoderOutput = new float[0][0];
            this.encoderOutputLen = 0;
            return;
        }
        
        ZipformerEncoderInputPreparer.PreparedEncoderInput preparedInput =
                ZipformerEncoderInputPreparer.prepare(features, fixedEncoderFrames, encoderIoContract);

        OnnxTensor xTensor = OnnxTensor.createTensor(environment, preparedInput.encoderInput);
        OnnxTensor xLensTensor = createTensor(environment, preparedInput.xLensTensorData);
        
        // Run encoder
        Map<String, OnnxTensor> encoderInputs = new HashMap<>();
        encoderInputs.put(ioSpec.encoderInputX, xTensor);
        encoderInputs.put(ioSpec.encoderInputXLens, xLensTensor);
        
        OrtSession.Result encoderResult = encoderSession.run(encoderInputs);
        
        // Extract encoder output
        OnnxTensor encoderOutTensor = (OnnxTensor) encoderResult.get(ioSpec.encoderOutput).get();
        OnnxTensor encoderOutLensTensor = getOptionalTensor(encoderResult, ioSpec.encoderOutputLens);
        EncoderFrames normalizedOutput = extractEncoderFrames(
                encoderOutTensor.getValue(),
                encoderOutTensor.getInfo().getShape(),
                encoderIoContract
        );

        this.encoderOutput = normalizedOutput.frames;
        this.encoderOutputLen = resolveActiveEncoderOutputLen(
                enablePhase1ValidOutputLength,
                normalizedOutput.outputLen,
                normalizedOutput.frames.length,
                encoderOutLensTensor == null ? null : encoderOutLensTensor.getValue(),
                encoderOutLensTensor == null ? null : encoderOutLensTensor.getInfo().getShape()
        );
        this.currentTimeStep = 0;
        this.lastEncoderInputFrames = features.length;
        this.lastValidEncoderSteps = encoderOutputLen;
        this.decoderOutputCache.clear();

        // Initialize beams
        initializeBeams();
        resetCheckpointsWithCurrentBeams();
        
        // Close tensors
        xTensor.close();
        xLensTensor.close();
        if (encoderOutLensTensor != null) {
            encoderOutLensTensor.close();
        }
        encoderOutTensor.close();
    }

    static EncoderFrames extractEncoderFrames(
            Object rawValue,
            long[] rawShape,
            AiHubIoContract ioContract
    ) {
        if (rawValue instanceof float[][][]) {
            float[][][] value = (float[][][]) rawValue;
            float[][] frames = value.length == 0 ? new float[0][0] : value[0];
            int outputLen = frames.length;
            if (rawShape != null && rawShape.length >= 2 && rawShape[1] > 0) {
                outputLen = Math.min(outputLen, (int) rawShape[1]);
            }
            return new EncoderFrames(frames, outputLen);
        }

        if (rawValue instanceof float[][]) {
            float[][] frames = (float[][]) rawValue;
            return new EncoderFrames(frames, frames.length);
        }

        if (rawValue instanceof float[]) {
            float[] flattened = (float[]) rawValue;
            long[] contractShape = resolveEncoderOutputShape(ioContract);
            if (contractShape.length >= 3 && contractShape[1] > 0 && contractShape[2] > 0) {
                int outputLen = (int) contractShape[1];
                int outputDim = (int) contractShape[2];
                float[][] frames = new float[outputLen][outputDim];
                int expectedValues = outputLen * outputDim;
                if (flattened.length < expectedValues) {
                    throw new IllegalArgumentException(
                            "Flattened encoder output is shorter than io_contract output shape: values="
                                    + flattened.length
                                    + " expected="
                                    + expectedValues
                    );
                }
                int cursor = 0;
                for (int timeIndex = 0; timeIndex < outputLen; timeIndex++) {
                    for (int dimIndex = 0; dimIndex < outputDim; dimIndex++) {
                        frames[timeIndex][dimIndex] = flattened[cursor++];
                    }
                }
                return new EncoderFrames(frames, outputLen);
            }
        }

        throw new IllegalArgumentException(
                "Unsupported encoder output value/shape: value="
                        + (rawValue == null ? "null" : rawValue.getClass())
                        + " shape="
                        + java.util.Arrays.toString(rawShape)
        );
    }

    static int resolveEncoderOutputLen(
            int fallbackLen,
            int availableFrames,
            Object rawLengthValue,
            long[] rawLengthShape
    ) {
        int resolved = extractEncoderOutputLength(rawLengthValue, rawLengthShape);
        if (resolved < 0) {
            resolved = fallbackLen;
        }
        if (availableFrames <= 0) {
            return Math.max(0, resolved);
        }
        return Math.max(0, Math.min(resolved, availableFrames));
    }

    static int resolveActiveEncoderOutputLen(
            boolean enablePhase1ValidOutputLength,
            int fallbackLen,
            int availableFrames,
            Object rawLengthValue,
            long[] rawLengthShape
    ) {
        if (!enablePhase1ValidOutputLength) {
            if (availableFrames <= 0) {
                return Math.max(0, fallbackLen);
            }
            return Math.max(0, Math.min(fallbackLen, availableFrames));
        }
        return resolveEncoderOutputLen(fallbackLen, availableFrames, rawLengthValue, rawLengthShape);
    }

    static int extractEncoderOutputLength(Object rawLengthValue, long[] rawLengthShape) {
        if (rawLengthValue == null) {
            return -1;
        }

        if (rawLengthValue instanceof long[]) {
            long[] values = (long[]) rawLengthValue;
            return values.length == 0 ? -1 : safeInt(values[0]);
        }

        if (rawLengthValue instanceof int[]) {
            int[] values = (int[]) rawLengthValue;
            return values.length == 0 ? -1 : Math.max(0, values[0]);
        }

        if (rawLengthValue instanceof long[][]) {
            long[][] values = (long[][]) rawLengthValue;
            return values.length == 0 || values[0] == null || values[0].length == 0 ? -1 : safeInt(values[0][0]);
        }

        if (rawLengthValue instanceof int[][]) {
            int[][] values = (int[][]) rawLengthValue;
            return values.length == 0 || values[0] == null || values[0].length == 0 ? -1 : Math.max(0, values[0][0]);
        }

        if (rawLengthValue instanceof Long) {
            return safeInt((Long) rawLengthValue);
        }

        if (rawLengthValue instanceof Integer) {
            return Math.max(0, (Integer) rawLengthValue);
        }

        if (rawLengthValue instanceof float[]) {
            float[] values = (float[]) rawLengthValue;
            return values.length == 0 ? -1 : Math.max(0, Math.round(values[0]));
        }

        if (rawLengthValue instanceof float[][]) {
            float[][] values = (float[][]) rawLengthValue;
            return values.length == 0 || values[0] == null || values[0].length == 0 ? -1 : Math.max(0, Math.round(values[0][0]));
        }

        return -1;
    }

    private static long[] resolveEncoderOutputShape(AiHubIoContract ioContract) {
        if (ioContract == null || !ioContract.isPresent()) {
            return new long[0];
        }
        for (AiHubIoContract.TensorSpec output : ioContract.outputs) {
            if (output != null && output.shape != null && output.shape.length >= 3) {
                return output.shape.clone();
            }
        }
        return new long[0];
    }

    private static OnnxTensor getOptionalTensor(OrtSession.Result result, String outputName) throws OrtException {
        if (result == null || outputName == null || outputName.trim().isEmpty()) {
            return null;
        }
        Optional<OnnxValue> value = result.get(outputName);
        if (value == null || !value.isPresent()) {
            return null;
        }
        OnnxValue onnxValue = value.get();
        return onnxValue instanceof OnnxTensor ? (OnnxTensor) onnxValue : null;
    }
    
    /**
     * Run one step of beam search decoding.
     * Returns true if there are more steps to process.
     */
    public boolean decodeStep() throws OrtException {
        if (currentTimeStep >= encoderOutputLen) {
            return false;
        }
        
        // Get current encoder frame
        float[][] encoderFrame = new float[][]{encoderOutput[currentTimeStep]};
        
        // Expand all current beams
        List<BeamHypothesis> newBeams = new ArrayList<>();
        
        for (BeamHypothesis beam : beams) {
            // Run decoder for this beam
            float[][] decoderOut = runDecoder(beam.tokens);
            
            // Run joiner
            float[] logits = runJoiner(encoderFrame, decoderOut);
            
            // Get top-K tokens (excluding blank)
            List<TokenScore> topTokens = getTopTokens(logits, activeBeamSize + 1);
            
            for (TokenScore ts : topTokens) {
                if (ts.tokenId == BLANK_TOKEN_ID) {
                    // Blank means stay in same beam, advance time
                    beam.blankScore += ts.score;
                    newBeams.add(beam);
                } else {
                    // Non-blank: expand with new token
                    BeamHypothesis newBeam = beam.copy();
                    newBeam.addToken(ts.tokenId, ts.score, currentTimeStep);
                    newBeams.add(newBeam);
                }
            }
        }
        
        // Prune beams to keep top beamSize
        beams = pruneBeams(newBeams, activeBeamSize);

        currentTimeStep++;
        lastDecodeSteps++;
        captureCheckpointIfNeeded();
        return currentTimeStep < encoderOutputLen;
    }
    
    /**
     * Get current partial decoding result (best beam).
     */
    public DecodeResult getPartialResult() {
        if (beams == null || beams.isEmpty()) {
            return new DecodeResult(Collections.emptyList(), Collections.emptyList(), 0, 0);
        }
        BeamHypothesis best = beams.get(0);
        return new DecodeResult(best.tokens, best.tokenTimeSteps, currentTimeStep, best.getTotalScore());
    }
    
    /**
     * Finalize decoding and return final result.
     */
    public DecodeResult finalizeDecode() {
        if (beams == null || beams.isEmpty()) {
            return new DecodeResult(Collections.emptyList(), Collections.emptyList(), 0, 0);
        }
        
        // Get best beam
        BeamHypothesis best = beams.get(0);
        return new DecodeResult(best.tokens, best.tokenTimeSteps, currentTimeStep, best.getTotalScore());
    }
    
    /**
     * Reset decoder state for new segment.
     */
    public void reset() {
        this.encoderOutput = null;
        this.encoderOutputLen = 0;
        this.currentTimeStep = 0;
        this.activeBeamSize = beamSize;
        this.decoderCacheEnabled = false;
        this.decoderOutputCache.clear();
        resetLastPerfCounters();
        initializeBeams();
        resetCheckpointsWithCurrentBeams();
    }

    public void setDecodePolicy(
            AsrConfig.InferenceConfig.PartialDecodeMode mode,
            int requestedBeamSize,
            boolean decoderCacheEnabled
    ) {
        this.activeBeamSize = resolveActiveBeamSize(mode, requestedBeamSize, beamSize);
        this.decoderCacheEnabled = decoderCacheEnabled;
    }

    public DecodePerfCounters getLastPerfCounters() {
        return new DecodePerfCounters(
                lastEncoderInputFrames,
                lastValidEncoderSteps,
                lastDecodeSteps,
                lastDecoderSessionRuns,
                lastJoinerSessionRuns
        );
    }

    public List<DecodeCheckpoint> copyCheckpoints() {
        List<DecodeCheckpoint> copies = new ArrayList<>(checkpoints.size());
        for (DecodeCheckpoint checkpoint : checkpoints) {
            copies.add(checkpoint.copy());
        }
        return copies;
    }

    public DecodeCheckpoint getCheckpointAtOrBefore(int timeStep) {
        for (int index = checkpoints.size() - 1; index >= 0; index--) {
            DecodeCheckpoint checkpoint = checkpoints.get(index);
            if (checkpoint.timeStep <= timeStep) {
                return checkpoint.copy();
            }
        }
        return checkpoints.isEmpty() ? null : checkpoints.get(0).copy();
    }

    public void restoreCheckpoint(DecodeCheckpoint checkpoint) {
        if (checkpoint == null) {
            initializeBeams();
            resetCheckpointsWithCurrentBeams();
            currentTimeStep = 0;
            return;
        }
        beams = checkpoint.copyBeams();
        currentTimeStep = Math.max(0, Math.min(checkpoint.timeStep, encoderOutputLen));
        checkpoints.clear();
        checkpoints.add(new DecodeCheckpoint(currentTimeStep, beams));
    }
    
    private void initializeBeams() {
        beams = new ArrayList<>();
        beams.add(new BeamHypothesis());
    }

    static int computeResumeStep(int lastDecodedTimeStep, int overlapSteps) {
        return Math.max(0, lastDecodedTimeStep - Math.max(0, overlapSteps));
    }

    static int resolveActiveBeamSize(
            AsrConfig.InferenceConfig.PartialDecodeMode mode,
            int requestedBeamSize,
            int defaultBeamSize
    ) {
        if (mode == AsrConfig.InferenceConfig.PartialDecodeMode.GREEDY) {
            return 1;
        }
        return Math.max(1, requestedBeamSize > 0 ? requestedBeamSize : defaultBeamSize);
    }

    static String buildDecoderCacheKey(List<Integer> tokens) {
        int seqLen = tokens == null ? 0 : tokens.size();
        int left = BLANK_TOKEN_ID;
        int right = BLANK_TOKEN_ID;
        if (seqLen >= 1) {
            right = tokens.get(seqLen - 1);
        }
        if (seqLen >= 2) {
            left = tokens.get(seqLen - 2);
        }
        return left + ":" + right;
    }
    
    private float[][] runDecoder(List<Integer> tokens) throws OrtException {
        String cacheKey = buildDecoderCacheKey(tokens);
        if (decoderCacheEnabled) {
            float[][] cached = decoderOutputCache.get(cacheKey);
            if (cached != null) {
                return cached;
            }
        }

        // Create token tensor [batch=1, 2]
        int seqLen = tokens.size();
        long[][] yData = new long[1][2];
        yData[0][0] = BLANK_TOKEN_ID;
        yData[0][1] = BLANK_TOKEN_ID;

        if (seqLen >= 1) yData[0][1] = tokens.get(seqLen - 1);
        if (seqLen >= 2) yData[0][0] = tokens.get(seqLen - 2);

        OnnxTensor yTensor = OnnxTensor.createTensor(environment, yData);

        //long[] yLensData = {1, seqLen};
        //OnnxTensor yLensTensor = OnnxTensor.createTensor(environment, yLensData);
        
        Map<String, OnnxTensor> decoderInputs = new HashMap<>();
        decoderInputs.put(ioSpec.decoderInputY, yTensor);
        //decoderInputs.put(ioSpec.decoderInputYLens, yLensTensor);

        lastDecoderSessionRuns++;
        OrtSession.Result decoderResult = decoderSession.run(decoderInputs);
        OnnxTensor decoderOutTensor = (OnnxTensor) decoderResult.get(ioSpec.decoderOutput).get();
        
        float[][] decoderOut = (float[][]) decoderOutTensor.getValue();
        float[][] lastFrame = new float[][]{decoderOut[0]};
        
        yTensor.close();
        //yLensTensor.close();
        decoderOutTensor.close();
        
        if (decoderCacheEnabled) {
            decoderOutputCache.put(cacheKey, lastFrame);
        }
        return lastFrame;
    }
    
    private float[] runJoiner(float[][] encoderOut, float[][] decoderOut) throws OrtException {
        // Joiner inputs: encoder_out [1, enc_dim], decoder_out [1, dec_dim]
        OnnxTensor encTensor = OnnxTensor.createTensor(environment, encoderOut);
        OnnxTensor decTensor = OnnxTensor.createTensor(environment, decoderOut);
        
        Map<String, OnnxTensor> joinerInputs = new HashMap<>();
        joinerInputs.put(ioSpec.joinerInputEncoder, encTensor);
        joinerInputs.put(ioSpec.joinerInputDecoder, decTensor);

        lastJoinerSessionRuns++;
        OrtSession.Result joinerResult = joinerSession.run(joinerInputs);
        OnnxTensor logitsTensor = (OnnxTensor) joinerResult.get(ioSpec.joinerOutput).get();
        
        float[] logits = ((float[][]) logitsTensor.getValue())[0];
        int vocabSize = logits.length;
        
        // Apply log softmax
        float maxLogit = Float.NEGATIVE_INFINITY;
        for (float v : logits) {
            if (v > maxLogit) maxLogit = v;
        }
        
        float sumExp = 0;
        for (int i = 0; i < vocabSize; i++) {
            sumExp += Math.exp(logits[i] - maxLogit);
        }
        
        float logSumExp = maxLogit + (float) Math.log(sumExp);
        float[] logProbs = new float[vocabSize];
        for (int i = 0; i < vocabSize; i++) {
            logProbs[i] = logits[i] - logSumExp;
        }
        
        encTensor.close();
        decTensor.close();
        logitsTensor.close();
        
        return logProbs;
    }
    
    private List<TokenScore> getTopTokens(float[] logProbs, int k) {
        // Simple selection algorithm for top-k
        PriorityQueue<TokenScore> pq = new PriorityQueue<>(k, Comparator.comparingDouble(a -> a.score));
        
        for (int i = 0; i < logProbs.length; i++) {
            if (pq.size() < k) {
                pq.offer(new TokenScore(i, logProbs[i]));
            } else if (logProbs[i] > pq.peek().score) {
                pq.poll();
                pq.offer(new TokenScore(i, logProbs[i]));
            }
        }
        
        List<TokenScore> result = new ArrayList<>(pq);
        result.sort((a, b) -> Float.compare(b.score, a.score)); // Descending
        return result;
    }

    static final class EncoderFrames {
        final float[][] frames;
        final int outputLen;

        EncoderFrames(float[][] frames, int outputLen) {
            this.frames = frames == null ? new float[0][0] : frames;
            this.outputLen = Math.max(0, outputLen);
        }
    }
    
    private List<BeamHypothesis> pruneBeams(List<BeamHypothesis> allBeams, int keepSize) {
        // Sort by score descending
        allBeams.sort((a, b) -> Float.compare(b.getTotalScore(), a.getTotalScore()));
        
        // Keep top beams
        return allBeams.subList(0, Math.min(keepSize, allBeams.size()));
    }

    private static OnnxTensor createTensor(OrtEnvironment environment, Object value) throws OrtException {
        if (value instanceof int[]) {
            return OnnxTensor.createTensor(environment, (int[]) value);
        }
        if (value instanceof long[]) {
            return OnnxTensor.createTensor(environment, (long[]) value);
        }
        throw new IllegalArgumentException("Unsupported encoder tensor input type: " + (value == null ? "null" : value.getClass()));
    }

    private static int safeInt(long value) {
        if (value <= 0L) {
            return 0;
        }
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }

    private void resetLastPerfCounters() {
        lastEncoderInputFrames = 0;
        lastValidEncoderSteps = 0;
        lastDecodeSteps = 0;
        lastDecoderSessionRuns = 0;
        lastJoinerSessionRuns = 0;
    }

    private void resetCheckpointsWithCurrentBeams() {
        checkpoints.clear();
        checkpoints.add(new DecodeCheckpoint(currentTimeStep, beams));
    }

    private void captureCheckpointIfNeeded() {
        if (beams == null) {
            return;
        }
        if (currentTimeStep == encoderOutputLen || currentTimeStep % CHECKPOINT_STRIDE == 0) {
            if (!checkpoints.isEmpty() && checkpoints.get(checkpoints.size() - 1).timeStep == currentTimeStep) {
                return;
            }
            checkpoints.add(new DecodeCheckpoint(currentTimeStep, beams));
        }
    }
    
    /**
     * Represents a beam hypothesis with token history and scores.
     */
    public static class BeamHypothesis {
        public List<Integer> tokens = new ArrayList<>();
        public float score = 0;
        public float blankScore = 0;
        public List<Integer> tokenTimeSteps = new ArrayList<>();
        
        public BeamHypothesis() {}
        
        public BeamHypothesis copy() {
            BeamHypothesis copy = new BeamHypothesis();
            copy.tokens = new ArrayList<>(this.tokens);
            copy.score = this.score;
            copy.blankScore = this.blankScore;
            copy.tokenTimeSteps = new ArrayList<>(this.tokenTimeSteps);
            return copy;
        }
        
        public void addToken(int tokenId, float tokenScore, int timeStep) {
            tokens.add(tokenId);
            score += tokenScore;
            tokenTimeSteps.add(timeStep);
        }
        
        public float getTotalScore() {
            return score + blankScore;
        }
    }
    
    /**
     * Token with score for beam expansion.
     */
    private static class TokenScore {
        final int tokenId;
        final float score;
        
        TokenScore(int tokenId, float score) {
            this.tokenId = tokenId;
            this.score = score;
        }
    }

    public static final class DecodeCheckpoint {
        public final int timeStep;
        private final List<BeamHypothesis> beams;

        public DecodeCheckpoint(int timeStep, List<BeamHypothesis> beams) {
            this.timeStep = Math.max(0, timeStep);
            this.beams = deepCopyBeams(beams);
        }

        public List<BeamHypothesis> copyBeams() {
            return deepCopyBeams(beams);
        }

        DecodeCheckpoint copy() {
            return new DecodeCheckpoint(timeStep, beams);
        }
    }

    public static final class DecodePerfCounters {
        public final int encoderInputFrames;
        public final int validEncoderSteps;
        public final int decodeSteps;
        public final int decoderSessionRuns;
        public final int joinerSessionRuns;

        DecodePerfCounters(
                int encoderInputFrames,
                int validEncoderSteps,
                int decodeSteps,
                int decoderSessionRuns,
                int joinerSessionRuns
        ) {
            this.encoderInputFrames = Math.max(0, encoderInputFrames);
            this.validEncoderSteps = Math.max(0, validEncoderSteps);
            this.decodeSteps = Math.max(0, decodeSteps);
            this.decoderSessionRuns = Math.max(0, decoderSessionRuns);
            this.joinerSessionRuns = Math.max(0, joinerSessionRuns);
        }
    }

    private static List<BeamHypothesis> deepCopyBeams(List<BeamHypothesis> sourceBeams) {
        List<BeamHypothesis> copies = new ArrayList<>();
        if (sourceBeams == null) {
            return copies;
        }
        for (BeamHypothesis beam : sourceBeams) {
            if (beam != null) {
                copies.add(beam.copy());
            }
        }
        return copies;
    }
    
    /**
     * Decode result containing token IDs and metadata.
     */
    public static class DecodeResult {
        public final List<Integer> tokenIds;
        public final List<Integer> tokenTimeSteps;
        public final int timeSteps;
        public final float score;
        
        public DecodeResult(List<Integer> tokenIds, List<Integer> tokenTimeSteps, int timeSteps, float score) {
            this.tokenIds = tokenIds != null ? tokenIds : Collections.emptyList();
            this.tokenTimeSteps = tokenTimeSteps != null ? tokenTimeSteps : Collections.emptyList();
            this.timeSteps = timeSteps;
            this.score = score;
        }
    }
}
