package com.navis.bkacs.asr.decoder;

import com.navis.bkacs.asr.api.WordTimestamp;
import com.navis.bkacs.asr.tokenizer.BpeTokenizer;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unit tests for TokenTimestampAligner.
 * Tests alignment of token-level timestamps to word-level timestamps.
 */
public class TokenTimestampAlignerTest {

    private TokenTimestampAligner aligner;
    private BpeTokenizer tokenizer;

    @Before
    public void setUp() {
        // Create vocab with BPE tokens
        Map<String, Integer> tokenToId = new HashMap<>();
        tokenToId.put("<blank>", 0);
        tokenToId.put("<unk>", 1);
        tokenToId.put("▁hello", 2);   // Word-start
        tokenToId.put("world", 3);  // Non-prefixed (continuation within word)
        tokenToId.put("▁test", 4);  // Word-start
        tokenToId.put("##ing", 5);  // Continuation

        tokenizer = new BpeTokenizer(tokenToId, new HashMap<>());
        aligner = new TokenTimestampAligner(tokenizer);
    }

    @Test
    public void emptyInput_returnsEmpty() {
        List<WordTimestamp> result = aligner.alignTokensToWords(
                Collections.emptyList(),
                Collections.emptyList(),
                1000L
        );
        Assert.assertTrue(result.isEmpty());
    }

    @Test
    public void singleWord_mapsCorrectTimeMs() {
        // One word: "hello" at token index 0, frame 5
        List<Integer> tokenIds = Arrays.asList(2);  // ▁hello
        List<Integer> tokenTimeSteps = Arrays.asList(5);
        long segmentStartMs = 1000L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("hello", result.get(0).getWord());
        Assert.assertEquals(1000L + 5 * 10, result.get(0).getStartMs());  // 1050ms
        Assert.assertEquals(1000L + 5 * 10 + 10, result.get(0).getEndMs());  // 1060ms
    }

    @Test
    public void multipleWords_mapsBoundaries() {
        // ▁hello + world: "world" has no prefix so it's continuation
        // Result is one word "helloworld"
        List<Integer> tokenIds = Arrays.asList(2, 3);  // ▁hello, world
        List<Integer> tokenTimeSteps = Arrays.asList(0, 5);  // hello at frame 0, world at frame 5
        long segmentStartMs = 2000L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("helloworld", result.get(0).getWord());
        Assert.assertEquals(2000L, result.get(0).getStartMs());  // frame 0 * 10ms
        Assert.assertEquals(2060L, result.get(0).getEndMs());    // frame 5 * 10ms + 10
    }

    @Test
    public void blankToken_filteredOut() {
        // BLANK tokens should be excluded
        // After filtering: ▁hello, world -> one word "helloworld"
        List<Integer> tokenIds = Arrays.asList(0, 2, 0, 3, 0);  // blank, ▁hello, blank, world, blank
        List<Integer> tokenTimeSteps = Arrays.asList(0, 1, 2, 3, 4);
        long segmentStartMs = 0L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("helloworld", result.get(0).getWord());
    }

    @Test
    public void timeConversion_uses10msFrameShift() {
        // Verify each frame = 10ms
        List<Integer> tokenIds = Arrays.asList(2);  // ▁hello
        List<Integer> tokenTimeSteps = Arrays.asList(10);  // frame 10
        long segmentStartMs = 500L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        // 500ms + 10 frames * 10ms/frame = 600ms start, 610ms end
        Assert.assertEquals(600L, result.get(0).getStartMs());
        Assert.assertEquals(610L, result.get(0).getEndMs());
    }

    @Test
    public void subwordTokens_groupedIntoSingleWord() {
        // "testing" = ▁test + ##ing should be one word
        List<Integer> tokenIds = Arrays.asList(4, 5);  // ▁test, ##ing
        List<Integer> tokenTimeSteps = Arrays.asList(2, 3);  // frames 2 and 3
        long segmentStartMs = 1000L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("testing", result.get(0).getWord());
        // Start from first token frame (2), end from last token frame (3)
        Assert.assertEquals(1020L, result.get(0).getStartMs());  // 1000 + 2*10
        Assert.assertEquals(1040L, result.get(0).getEndMs());    // 1000 + 3*10 + 10
    }

    @Test
    public void consecutiveWords_correctTimestamps() {
        // Verify timestamps are monotonically increasing
        List<Integer> tokenIds = Arrays.asList(2, 4, 3);  // ▁hello, ▁test, world
        List<Integer> tokenTimeSteps = Arrays.asList(0, 2, 5);
        long segmentStartMs = 0L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        // Should have at least 1 word
        Assert.assertTrue("Should have at least one word", result.size() >= 1);

        // Verify timestamps are monotonically increasing
        for (int i = 1; i < result.size(); i++) {
            Assert.assertTrue(result.get(i).getStartMs() >= result.get(i - 1).getEndMs());
        }
    }

    @Test
    public void missingTimeSteps_defaultsToIndex() {
        // If tokenTimeSteps is shorter than tokenIds, use index as fallback
        // ▁hello + world -> one word "helloworld"
        List<Integer> tokenIds = Arrays.asList(2, 3);  // ▁hello, world
        List<Integer> tokenTimeSteps = Arrays.asList(5);  // Only one timestep
        long segmentStartMs = 1000L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        Assert.assertEquals(1, result.size());
        // The combined word starts at timestep 5 for hello, index 1 for world
        // But since it's one word spanning both, start is from hello
        Assert.assertEquals(1050L, result.get(0).getStartMs());
    }

    @Test
    public void allBlankTokens_returnsEmpty() {
        List<Integer> tokenIds = Arrays.asList(0, 0, 0);  // All blanks
        List<Integer> tokenTimeSteps = Arrays.asList(0, 1, 2);
        long segmentStartMs = 0L;

        List<WordTimestamp> result = aligner.alignTokensToWords(tokenIds, tokenTimeSteps, segmentStartMs);

        Assert.assertTrue(result.isEmpty());
    }
}
