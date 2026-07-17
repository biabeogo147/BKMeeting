package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class BenchmarkQualityValidatorTest {
    @Test
    public void resolvesFirstFiveTopOneTokensFromVpcdLogits() {
        float[][][] logits = new float[1][5][4];
        logits[0][0][1] = 2.0f;
        logits[0][1][3] = 4.0f;
        logits[0][2][0] = 3.0f;
        logits[0][3][2] = 8.0f;
        logits[0][4][1] = 5.0f;

        assertArrayEquals(
                new int[]{1, 3, 0, 2, 1},
                BenchmarkQualityValidator.firstFiveTopOne(logits)
        );
    }

    @Test
    public void comparesZipformerTokenIdsWithoutTreatingScoresAsQuality() {
        assertTrue(BenchmarkQualityValidator.matchesTokenIds(
                Arrays.asList(5, 7, 9),
                Arrays.asList(5.0, 7.0, 9.0)
        ));
        assertFalse(BenchmarkQualityValidator.matchesTokenIds(
                Arrays.asList(5, 7),
                Arrays.asList(5.0, 8.0)
        ));
    }
}
