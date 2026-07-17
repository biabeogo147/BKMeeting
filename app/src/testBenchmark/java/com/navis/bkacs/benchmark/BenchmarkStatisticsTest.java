package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class BenchmarkStatisticsTest {
    @Test
    public void calculatesNearestRankP95AndPopulationDeviation() {
        List<Double> observations = new ArrayList<>();
        for (int value = 1; value <= 100; value++) {
            observations.add((double) value);
        }

        BenchmarkStatistics result = BenchmarkStatistics.from(observations);

        assertEquals(50.5, result.medianMs, 0.000001);
        assertEquals(95.0, result.p95Ms, 0.000001);
        assertEquals(1.0, result.minMs, 0.000001);
        assertEquals(100.0, result.maxMs, 0.000001);
        assertEquals(50.5, result.meanMs, 0.000001);
        assertEquals(28.8660700477, result.populationStddevMs, 0.000001);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonFiniteLatency() {
        BenchmarkStatistics.from(java.util.Arrays.asList(1.0, Double.NaN));
    }
}
