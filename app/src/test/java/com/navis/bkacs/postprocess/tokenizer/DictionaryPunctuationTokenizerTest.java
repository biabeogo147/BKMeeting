package com.navis.bkacs.postprocess.tokenizer;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class DictionaryPunctuationTokenizerTest {
    @Test
    public void encode_buildsTokenIdsWithWordBoundaryAndEos() {
        DictionaryPunctuationTokenizer tokenizer = createTokenizer();

        long[] ids = tokenizer.encode("xin chao", 8);

        Assert.assertArrayEquals(new long[]{4L, 5L, 2L}, ids);
    }

    @Test
    public void decode_skipsSpecialTokensAndCleansPunctuationSpacing() {
        DictionaryPunctuationTokenizer tokenizer = createTokenizer();

        String text = tokenizer.decode(Arrays.asList(2, 4, 5, 6, 2));

        Assert.assertEquals("xin chao,", text);
    }

    private static DictionaryPunctuationTokenizer createTokenizer() {
        Map<String, Integer> tokenToId = new HashMap<>();
        tokenToId.put("<s>", 0);
        tokenToId.put("<pad>", 1);
        tokenToId.put("</s>", 2);
        tokenToId.put("<unk>", 3);
        tokenToId.put("\u2581xin", 4);
        tokenToId.put("\u2581chao", 5);
        tokenToId.put(",", 6);

        List<String> idToToken = Arrays.asList("<s>", "<pad>", "</s>", "<unk>", "\u2581xin", "\u2581chao", ",");

        return new DictionaryPunctuationTokenizer(
                tokenToId,
                idToToken,
                new HashSet<>(Arrays.asList(0, 1, 2, 3)),
                1,
                2,
                2,
                64,
                3
        );
    }
}
