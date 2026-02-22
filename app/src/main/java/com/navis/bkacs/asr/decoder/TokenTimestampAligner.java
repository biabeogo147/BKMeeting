package com.navis.bkacs.asr.decoder;

import com.navis.bkacs.asr.api.WordTimestamp;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Aligns token-level timestamps to word-level timestamps.
 * Maps transducer token emission times to word boundaries using BPE tokenization.
 */
public class TokenTimestampAligner {
    private static final int FRAME_SHIFT_MS = 10; // 10ms per encoder frame
    private static final int BLANK_TOKEN_ID = 0;
    
    private final BpeTokenizer tokenizer;
    
    public TokenTimestampAligner(BpeTokenizer tokenizer) {
        this.tokenizer = tokenizer;
    }
    
    /**
     * Convert token IDs with emission timestamps to word-level timestamps.
     * 
     * @param tokenIds List of token IDs emitted during decoding
     * @param tokenTimeSteps Frame index when each token was emitted
     * @param segmentStartMs Absolute start time of the segment in milliseconds
     * @return List of WordTimestamp objects with word-level timing
     */
    public List<WordTimestamp> alignTokensToWords(
            List<Integer> tokenIds,
            List<Integer> tokenTimeSteps,
            long segmentStartMs) {
        
        if (tokenIds == null || tokenIds.isEmpty()) {
            return Collections.emptyList();
        }
        
        // Filter out blank tokens and build token-time pairs
        List<TokenTime> nonBlankTokens = new ArrayList<>();
        for (int i = 0; i < tokenIds.size(); i++) {
            int tokenId = tokenIds.get(i);
            if (tokenId != BLANK_TOKEN_ID) {
                int timeStep = i < tokenTimeSteps.size() ? tokenTimeSteps.get(i) : i;
                nonBlankTokens.add(new TokenTime(tokenId, timeStep));
            }
        }
        
        if (nonBlankTokens.isEmpty()) {
            return Collections.emptyList();
        }
        
        // Group tokens into words using BPE boundaries
        List<WordTokenRange> wordRanges = groupTokensIntoWords(nonBlankTokens);
        
        // Map to WordTimestamp with ms conversion
        List<WordTimestamp> wordTimestamps = new ArrayList<>();
        for (WordTokenRange range : wordRanges) {
            long startMs = segmentStartMs + (range.startFrame * FRAME_SHIFT_MS);
            long endMs = segmentStartMs + (range.endFrame * FRAME_SHIFT_MS) + FRAME_SHIFT_MS;
            
            // Decode tokens to word text
            String word = decodeTokens(range.tokens);
            
            wordTimestamps.add(new WordTimestamp(word, startMs, endMs));
        }
        
        return wordTimestamps;
    }
    
    /**
     * Group consecutive BPE tokens into words based on subword prefixes.
     */
    private List<WordTokenRange> groupTokensIntoWords(List<TokenTime> tokens) {
        List<WordTokenRange> words = new ArrayList<>();
        
        List<Integer> currentWordTokens = new ArrayList<>();
        int currentWordStartFrame = -1;
        int currentWordEndFrame = -1;
        
        for (int i = 0; i < tokens.size(); i++) {
            TokenTime tt = tokens.get(i);
            String tokenStr = tokenizer.decode(Collections.singletonList(tt.tokenId));
            
            // Check if this token starts a new word
            // Only tokens with ▁ prefix start new words
            // Tokens with ## or no prefix are continuations of current word
            boolean startsNewWord = tokenStr.startsWith("▁");
            
            if (startsNewWord && !currentWordTokens.isEmpty()) {
                // Save previous word
                words.add(new WordTokenRange(
                    new ArrayList<>(currentWordTokens),
                    currentWordStartFrame,
                    currentWordEndFrame
                ));
                currentWordTokens.clear();
            }
            
            if (currentWordTokens.isEmpty()) {
                currentWordStartFrame = tt.timeStep;
            }
            
            currentWordTokens.add(tt.tokenId);
            currentWordEndFrame = tt.timeStep;
        }
        
        // Add final word
        if (!currentWordTokens.isEmpty()) {
            words.add(new WordTokenRange(
                new ArrayList<>(currentWordTokens),
                currentWordStartFrame,
                currentWordEndFrame
            ));
        }
        
        return words;
    }
    
    /**
     * Decode a list of token IDs to a word string.
     */
    private String decodeTokens(List<Integer> tokenIds) {
        StringBuilder sb = new StringBuilder();
        for (int id : tokenIds) {
            String token = tokenizer.decode(Collections.singletonList(id));
            
            // Handle BPE prefixes
            if (token.startsWith("▁")) {
                if (sb.length() > 0) {
                    sb.append(" ");
                }
                sb.append(token.substring(1));
            } else if (token.startsWith("##")) {
                sb.append(token.substring(2));
            } else if (token.startsWith("_")) {
                if (sb.length() > 0) {
                    sb.append(" ");
                }
                sb.append(token.substring(1));
            } else {
                sb.append(token);
            }
        }
        return sb.toString().trim();
    }
    
    /**
     * Represents a token with its emission time step.
     */
    private static class TokenTime {
        final int tokenId;
        final int timeStep;
        
        TokenTime(int tokenId, int timeStep) {
            this.tokenId = tokenId;
            this.timeStep = timeStep;
        }
    }
    
    /**
     * Represents a word with its token IDs and frame range.
     */
    private static class WordTokenRange {
        final List<Integer> tokens;
        final int startFrame;
        final int endFrame;
        
        WordTokenRange(List<Integer> tokens, int startFrame, int endFrame) {
            this.tokens = tokens;
            this.startFrame = startFrame;
            this.endFrame = endFrame;
        }
    }
}
