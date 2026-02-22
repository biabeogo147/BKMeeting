package com.navis.bkacs.asr.decoder;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.asr.model.OnnxModelInspector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Beam search decoder for transducer ASR models.
 * Runs encoder, decoder, and joiner ONNX sessions with beam search.
 */
public class BeamSearchTransducerDecoder {
    private static final int BLANK_TOKEN_ID = 0;
    private static final int BEAM_SIZE_DEFAULT = 5;
    
    private final OrtEnvironment environment;
    private final OrtSession encoderSession;
    private final OrtSession decoderSession;
    private final OrtSession joinerSession;
    private final OnnxModelInspector.ModelIoSpec ioSpec;
    private final int beamSize;
    
    private float[][] encoderOutput; // [time][encoderDim]
    private int encoderOutputLen;
    private List<BeamHypothesis> beams;
    private int currentTimeStep;
    
    public BeamSearchTransducerDecoder(
            OrtEnvironment environment,
            OrtSession encoderSession,
            OrtSession decoderSession,
            OrtSession joinerSession,
            OnnxModelInspector.ModelIoSpec ioSpec,
            int beamSize) throws OrtException {
        this.environment = environment;
        this.encoderSession = encoderSession;
        this.decoderSession = decoderSession;
        this.joinerSession = joinerSession;
        this.ioSpec = ioSpec;
        this.beamSize = beamSize > 0 ? beamSize : BEAM_SIZE_DEFAULT;
        reset();
    }
    
    /**
     * Run encoder on features and prepare for decoding.
     */
    public void encodeFeatures(float[][] features) throws OrtException {
        if (features == null || features.length == 0) {
            this.encoderOutput = new float[0][0];
            this.encoderOutputLen = 0;
            return;
        }
        
        int numFrames = features.length;
        int numBins = features[0].length;
        
        // Create input tensor [batch=1, time, mel_bins]
        float[] flatFeatures = new float[numFrames * numBins];
        for (int t = 0; t < numFrames; t++) {
            System.arraycopy(features[t], 0, flatFeatures, t * numBins, numBins);
        }
        
        OnnxTensor xTensor = OnnxTensor.createTensor(environment, flatFeatures);
        
        long[] xLensData = {numFrames};
        OnnxTensor xLensTensor = OnnxTensor.createTensor(environment, xLensData);
        
        // Run encoder
        Map<String, OnnxTensor> encoderInputs = new HashMap<>();
        encoderInputs.put(ioSpec.encoderInputX, xTensor);
        encoderInputs.put(ioSpec.encoderInputXLens, xLensTensor);
        
        OrtSession.Result encoderResult = encoderSession.run(encoderInputs);
        
        // Extract encoder output
        OnnxTensor encoderOutTensor = (OnnxTensor) encoderResult.get(ioSpec.encoderOutput).get();
        long[] encoderOutShape = encoderOutTensor.getInfo().getShape();
        int outTime = (int) encoderOutShape[1];
        int outDim = (int) encoderOutShape[2];
        
        float[] flatEncoderOut = (float[]) encoderOutTensor.getValue();
        this.encoderOutput = new float[outTime][outDim];
        for (int t = 0; t < outTime; t++) {
            System.arraycopy(flatEncoderOut, t * outDim, this.encoderOutput[t], 0, outDim);
        }
        this.encoderOutputLen = outTime;
        this.currentTimeStep = 0;
        
        // Initialize beams
        initializeBeams();
        
        // Close tensors
        xTensor.close();
        xLensTensor.close();
        encoderOutTensor.close();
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
        float[] encoderFrame = encoderOutput[currentTimeStep];
        
        // Expand all current beams
        List<BeamHypothesis> newBeams = new ArrayList<>();
        
        for (BeamHypothesis beam : beams) {
            // Run decoder for this beam
            float[] decoderOut = runDecoder(beam.tokens);
            
            // Run joiner
            float[] logits = runJoiner(encoderFrame, decoderOut);
            
            // Get top-K tokens (excluding blank)
            List<TokenScore> topTokens = getTopTokens(logits, beamSize + 1);
            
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
        beams = pruneBeams(newBeams, beamSize);
        
        currentTimeStep++;
        return currentTimeStep < encoderOutputLen;
    }
    
    /**
     * Get current partial decoding result (best beam).
     */
    public DecodeResult getPartialResult() {
        if (beams == null || beams.isEmpty()) {
            return new DecodeResult(Collections.emptyList(), 0, 0);
        }
        BeamHypothesis best = beams.get(0);
        return new DecodeResult(best.tokens, currentTimeStep, best.getTotalScore());
    }
    
    /**
     * Finalize decoding and return final result.
     */
    public DecodeResult finalizeDecode() {
        if (beams == null || beams.isEmpty()) {
            return new DecodeResult(Collections.emptyList(), 0, 0);
        }
        
        // Get best beam
        BeamHypothesis best = beams.get(0);
        return new DecodeResult(best.tokens, currentTimeStep, best.getTotalScore());
    }
    
    /**
     * Reset decoder state for new segment.
     */
    public void reset() {
        this.encoderOutput = null;
        this.encoderOutputLen = 0;
        this.currentTimeStep = 0;
        initializeBeams();
    }
    
    private void initializeBeams() {
        beams = new ArrayList<>();
        beams.add(new BeamHypothesis());
    }
    
    private float[] runDecoder(List<Integer> tokens) throws OrtException {
        // Create token tensor [batch=1, seq_len]
        int seqLen = Math.max(1, tokens.size());
        long[] yShape = {1, seqLen};
        long[] yData = new long[seqLen];
        
        if (tokens.isEmpty()) {
            yData[0] = BLANK_TOKEN_ID;
        } else {
            for (int i = 0; i < tokens.size(); i++) {
                yData[i] = tokens.get(i);
            }
        }
        
        OnnxTensor yTensor = OnnxTensor.createTensor(environment, yData);
        
        long[] yLensData = {seqLen};
        OnnxTensor yLensTensor = OnnxTensor.createTensor(environment, yLensData);
        
        Map<String, OnnxTensor> decoderInputs = new HashMap<>();
        decoderInputs.put(ioSpec.decoderInputY, yTensor);
        decoderInputs.put(ioSpec.decoderInputYLens, yLensTensor);
        
        OrtSession.Result decoderResult = decoderSession.run(decoderInputs);
        OnnxTensor decoderOutTensor = (OnnxTensor) decoderResult.get(ioSpec.decoderOutput).get();
        
        float[] decoderOut = (float[]) decoderOutTensor.getValue();
        int decoderDim = ioSpec.decoderOutputDim;
        float[] lastFrame = new float[decoderDim];
        System.arraycopy(decoderOut, (seqLen - 1) * decoderDim, lastFrame, 0, decoderDim);
        
        yTensor.close();
        yLensTensor.close();
        decoderOutTensor.close();
        
        return lastFrame;
    }
    
    private float[] runJoiner(float[] encoderOut, float[] decoderOut) throws OrtException {
        // Joiner inputs: encoder_out [1, 1, enc_dim], decoder_out [1, 1, dec_dim]
        OnnxTensor encTensor = OnnxTensor.createTensor(environment, encoderOut);
        OnnxTensor decTensor = OnnxTensor.createTensor(environment, decoderOut);
        
        Map<String, OnnxTensor> joinerInputs = new HashMap<>();
        joinerInputs.put(ioSpec.joinerInputEncoder, encTensor);
        joinerInputs.put(ioSpec.joinerInputDecoder, decTensor);
        
        OrtSession.Result joinerResult = joinerSession.run(joinerInputs);
        OnnxTensor logitsTensor = (OnnxTensor) joinerResult.get(ioSpec.joinerOutput).get();
        
        float[] logits = (float[]) logitsTensor.getValue();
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
    
    private List<BeamHypothesis> pruneBeams(List<BeamHypothesis> allBeams, int keepSize) {
        // Sort by score descending
        allBeams.sort((a, b) -> Float.compare(b.getTotalScore(), a.getTotalScore()));
        
        // Keep top beams
        return allBeams.subList(0, Math.min(keepSize, allBeams.size()));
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
    
    /**
     * Decode result containing token IDs and metadata.
     */
    public static class DecodeResult {
        public final List<Integer> tokenIds;
        public final int timeSteps;
        public final float score;
        
        public DecodeResult(List<Integer> tokenIds, int timeSteps, float score) {
            this.tokenIds = tokenIds != null ? tokenIds : Collections.emptyList();
            this.timeSteps = timeSteps;
            this.score = score;
        }
    }
}
