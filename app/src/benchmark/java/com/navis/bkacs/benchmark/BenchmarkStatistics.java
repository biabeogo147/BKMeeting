package com.navis.bkacs.benchmark;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BenchmarkStatistics {
    public final double medianMs;
    public final double p95Ms;
    public final double minMs;
    public final double maxMs;
    public final double meanMs;
    public final double populationStddevMs;

    private BenchmarkStatistics(
            double medianMs,
            double p95Ms,
            double minMs,
            double maxMs,
            double meanMs,
            double populationStddevMs
    ) {
        this.medianMs = medianMs;
        this.p95Ms = p95Ms;
        this.minMs = minMs;
        this.maxMs = maxMs;
        this.meanMs = meanMs;
        this.populationStddevMs = populationStddevMs;
    }

    public static BenchmarkStatistics from(List<Double> observations) {
        if (observations == null || observations.isEmpty()) {
            throw new IllegalArgumentException("Benchmark observations must not be empty");
        }
        List<Double> ordered = new ArrayList<>(observations.size());
        double sum = 0.0;
        for (Double observation : observations) {
            if (observation == null || !Double.isFinite(observation)) {
                throw new IllegalArgumentException("Benchmark observations must be finite");
            }
            ordered.add(observation);
            sum += observation;
        }
        Collections.sort(ordered);
        double mean = sum / ordered.size();
        double squaredDeviation = 0.0;
        for (double value : ordered) {
            double delta = value - mean;
            squaredDeviation += delta * delta;
        }
        double median;
        int midpoint = ordered.size() / 2;
        if (ordered.size() % 2 == 0) {
            median = (ordered.get(midpoint - 1) + ordered.get(midpoint)) / 2.0;
        } else {
            median = ordered.get(midpoint);
        }
        int p95Index = Math.max(0, (int) Math.ceil(ordered.size() * 0.95) - 1);
        return new BenchmarkStatistics(
                median,
                ordered.get(p95Index),
                ordered.get(0),
                ordered.get(ordered.size() - 1),
                mean,
                Math.sqrt(squaredDeviation / ordered.size())
        );
    }
}
