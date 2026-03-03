package com.navis.bkacs.asr.tokenizer;

import android.content.Context;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * BPE tokenizer for transducer ASR models.
 * Loads BPE model from assets and provides token ID ↔ text conversion.
 */
public class BpeTokenizer {
    private static final int BLANK_TOKEN_ID = 0;
    private static final int UNK_TOKEN_ID = 1;
    
    private final Map<String, Integer> tokenToId;
    private final Map<Integer, String> idToToken;
    private final Map<String, String> merges;
    private final List<String> vocab;
    
    public BpeTokenizer(Map<String, Integer> tokenToId, Map<String, String> merges) {
        this.tokenToId = tokenToId;
        this.merges = merges;
        this.vocab = new ArrayList<>(Collections.nCopies(tokenToId.size(), ""));
        for (Map.Entry<String, Integer> entry : tokenToId.entrySet()) {
            vocab.set(entry.getValue(), entry.getKey());
        }
        this.idToToken = new HashMap<>();
        for (int i = 0; i < vocab.size(); i++) {
            idToToken.put(i, vocab.get(i));
        }
    }
    
    /**
     * Load BPE tokenizer from tokens.txt.
     * Format: one token per line, ID = line index (0-based)
     * @param context Android context
     * @param assetPath Path to tokens.txt in assets (e.g., "zipformer/tokens.txt")
     * @return Initialized BpeTokenizer
     * @throws IOException if loading fails
     */
    public static BpeTokenizer loadFromAssets(Context context, String assetPath) throws IOException {
        try (InputStream is = context.getAssets().open(assetPath);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            
            Map<String, Integer> tokenToId = new HashMap<>();
            Map<String, String> merges = new HashMap<>();
            
            String line;
            int id = 0;
            
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                
                // Format: token_string (ID is implicit by line order)
                tokenToId.put(line, id);
                id++;
            }
            
            return new BpeTokenizer(tokenToId, merges);
        }
    }
    
    /**
     * Decode token IDs to text string.
     */
    public String decode(List<Integer> tokenIds) {
        StringBuilder sb = new StringBuilder();
        for (int id : tokenIds) {
            if (id == BLANK_TOKEN_ID || id == UNK_TOKEN_ID) {
                continue;
            }
            String token = idToToken.getOrDefault(id, "");

            // Remove ID, only return word
            String[] parts = token.trim().split("\\s+");
            token = parts[0];

            // Handle BPE subword prefix (e.g., "▁" or "##")
            if (token.startsWith("▁")) {
                if (sb.length() > 0) {
                    sb.append(" ");
                }
                sb.append(token.substring(1));
            } else if (token.startsWith("##")) {
                sb.append(token.substring(2));
            } else {
                // Non-prefixed token is continuation of current word (no space)
                sb.append(token);
            }
        }
        return sb.toString().trim();
    }
    
    /**
     * Decode with word-level token boundaries.
     * Returns list of (word, startTokenIndex, endTokenIndex) for timestamp alignment.
     */
    public List<WordTokenRange> decodeWithRanges(List<Integer> tokenIds) {
        List<WordTokenRange> words = new ArrayList<>();
        StringBuilder currentWord = new StringBuilder();
        int wordStartIdx = -1;
        
        for (int i = 0; i < tokenIds.size(); i++) {
            int id = tokenIds.get(i);
            if (id == BLANK_TOKEN_ID || id == UNK_TOKEN_ID) {
                continue;
            }
            
            String token = idToToken.getOrDefault(id, "");
            // Only tokens with ▁ prefix start new words
            // Tokens with ## or no prefix are continuations
            boolean isWordStart = token.startsWith("▁");
            
            if (isWordStart && currentWord.length() > 0) {
                // Save previous word
                words.add(new WordTokenRange(
                    currentWord.toString(),
                    wordStartIdx,
                    i - 1
                ));
                currentWord = new StringBuilder();
            }
            
            if (wordStartIdx == -1) {
                wordStartIdx = i;
            }
            
            // Strip prefix and append
            if (token.startsWith("▁")) {
                currentWord.append(token.substring(1));
            } else if (token.startsWith("##")) {
                currentWord.append(token.substring(2));
            } else {
                currentWord.append(token);
            }
        }
        
        // Add final word
        if (currentWord.length() > 0) {
            words.add(new WordTokenRange(
                currentWord.toString(),
                wordStartIdx,
                tokenIds.size() - 1
            ));
        }
        
        return words;
    }
    
    public int getBlankTokenId() {
        return BLANK_TOKEN_ID;
    }
    
    public int getVocabSize() {
        return vocab.size();
    }
    
    /**
     * Represents a decoded word with its token index range.
     */
    public static class WordTokenRange {
        public final String word;
        public final int startTokenIndex;
        public final int endTokenIndex;
        
        public WordTokenRange(String word, int startTokenIndex, int endTokenIndex) {
            this.word = word;
            this.startTokenIndex = startTokenIndex;
            this.endTokenIndex = endTokenIndex;
        }
    }
}
