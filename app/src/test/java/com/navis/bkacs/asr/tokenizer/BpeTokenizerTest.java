package com.navis.bkacs.asr.tokenizer;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Unit tests for BpeTokenizer.
 * Tests BPE tokenization, decoding with prefixes, and edge cases.
 */
public class BpeTokenizerTest {

    private BpeTokenizer tokenizer;

    @Before
    public void setUp() {
        // Create a simple vocab: <blank>, <unk>, hello, world, ▁test, ##ing
        Map<String, Integer> tokenToId = new HashMap<>();
        tokenToId.put("<blank>", 0);
        tokenToId.put("<unk>", 1);
        tokenToId.put("hello", 2);
        tokenToId.put("world", 3);
        tokenToId.put("▁test", 4);  // Word-start token
        tokenToId.put("##ing", 5);  // Continuation token
        tokenToId.put("runn", 6);      // Non-prefixed, combines with ##ing -> "running"
        tokenToId.put("ning", 7);   // Non-prefixed continuation

        Map<String, String> merges = new HashMap<>();
        tokenizer = new BpeTokenizer(tokenToId, merges);
    }

    @Test
    public void constructor_createsVocabMapping() {
        Assert.assertEquals(8, tokenizer.getVocabSize());
        Assert.assertEquals(0, tokenizer.getBlankTokenId());
    }

    @Test
    public void decode_emptyInput_returnsEmptyString() {
        String result = tokenizer.decode(Collections.emptyList());
        Assert.assertEquals("", result);
    }

    @Test
    public void decode_skipsBlankAndUnk() {
        List<Integer> tokenIds = Arrays.asList(0, 2, 1, 3, 0);  // blank, hello, unk, world, blank
        String result = tokenizer.decode(tokenIds);
        // Expect "helloworld" because both "hello" and "world" have no prefix
        // and are treated as continuations (concatenated without space)
        Assert.assertEquals("helloworld", result);
    }

    @Test
    public void decode_handlesWordStartPrefix_UnderscoreBar() {
        // ▁test should produce " test" with space before
        List<Integer> tokenIds = Arrays.asList(4);  // ▁test
        String result = tokenizer.decode(tokenIds);
        Assert.assertEquals("test", result);
    }

    @Test
    public void decode_handlesContinuationPrefix_HashHash() {
        // ##ing should concatenate without space
        List<Integer> tokenIds = Arrays.asList(4, 5);  // ▁test + ##ing = "testing"
        String result = tokenizer.decode(tokenIds);
        Assert.assertEquals("testing", result);
    }

    @Test
    public void decode_handlesMixedPrefixes() {
        // ▁run + ##ing + ▁test = "running test"
        List<Integer> tokenIds = Arrays.asList(6, 5, 4);
        String result = tokenizer.decode(tokenIds);
        Assert.assertEquals("running test", result);
    }

    @Test
    public void decode_handlesNonPrefixedContinuation() {
        // ▁test + ning = "testning" (no space, no prefix stripping)
        List<Integer> tokenIds = Arrays.asList(4, 7);
        String result = tokenizer.decode(tokenIds);
        Assert.assertEquals("testning", result);
    }

    @Test
    public void decode_singleTokenNoPrefix() {
        List<Integer> tokenIds = Arrays.asList(2);  // hello
        String result = tokenizer.decode(tokenIds);
        Assert.assertEquals("hello", result);
    }

    @Test
    public void decode_multipleWordsWithSpaces() {
        // hello world test
        List<Integer> tokenIds = Arrays.asList(2, 3, 4);  // hello, world, ▁test
        String result = tokenizer.decode(tokenIds);
        // hello + world + ▁test = "helloworld test"
        // "hello" and "world" have no prefix so they concatenate
        // "▁test" has prefix so it starts a new word with space
        Assert.assertEquals("helloworld test", result);
    }

    @Test
    public void decode_unknownTokenId_returnsEmpty() {
        List<Integer> tokenIds = Arrays.asList(999);  // Unknown ID
        String result = tokenizer.decode(tokenIds);
        Assert.assertEquals("", result);
    }

    @Test
    public void decodeWithRanges_emptyInput_returnsEmpty() {
        List<BpeTokenizer.WordTokenRange> result = tokenizer.decodeWithRanges(Collections.emptyList());
        Assert.assertTrue(result.isEmpty());
    }

    @Test
    public void decodeWithRanges_skipsBlankAndUnk() {
        List<Integer> tokenIds = Arrays.asList(0, 2, 1, 3);  // blank, hello, unk, world
        List<BpeTokenizer.WordTokenRange> result = tokenizer.decodeWithRanges(tokenIds);
        // After skipping blank and unk, only "hello" and "world" remain
        // Both have no prefix so they form one word "helloworld"
        Assert.assertEquals(1, result.size());
        Assert.assertEquals("helloworld", result.get(0).word);
    }

    @Test
    public void decodeWithRanges_singleWord() {
        List<Integer> tokenIds = Arrays.asList(2);  // hello
        List<BpeTokenizer.WordTokenRange> result = tokenizer.decodeWithRanges(tokenIds);
        Assert.assertEquals(1, result.size());
        Assert.assertEquals("hello", result.get(0).word);
        Assert.assertEquals(0, result.get(0).startTokenIndex);
        Assert.assertEquals(0, result.get(0).endTokenIndex);
    }

    @Test
    public void decodeWithRanges_multipleSubwordTokens() {
        // ▁test + ##ing = "testing" as one word
        List<Integer> tokenIds = Arrays.asList(4, 5);
        List<BpeTokenizer.WordTokenRange> result = tokenizer.decodeWithRanges(tokenIds);
        Assert.assertEquals(1, result.size());
        Assert.assertEquals("testing", result.get(0).word);
        Assert.assertEquals(0, result.get(0).startTokenIndex);
        Assert.assertEquals(1, result.get(0).endTokenIndex);
    }

    @Test
    public void decodeWithRanges_newWordStartsWithUnderscoreBar() {
        // ##ing (continuation) then ▁test (new word) -> split
        List<Integer> tokenIds = Arrays.asList(5, 4);  // ##ing, ▁test
        List<BpeTokenizer.WordTokenRange> result = tokenizer.decodeWithRanges(tokenIds);
        Assert.assertEquals(2, result.size());
        Assert.assertEquals("ing", result.get(0).word);
        Assert.assertEquals("test", result.get(1).word);
    }

    @Test
    public void decodeWithRanges_newWordStartsWithHashHash() {
        // hello + ##ing -> "helloing" as one word
        // Both have no prefix (## is continuation), so concatenated
        List<Integer> tokenIds = Arrays.asList(2, 5);  // hello, ##ing
        List<BpeTokenizer.WordTokenRange> result = tokenizer.decodeWithRanges(tokenIds);
        Assert.assertEquals(1, result.size());
        Assert.assertEquals("helloing", result.get(0).word);
    }
}
