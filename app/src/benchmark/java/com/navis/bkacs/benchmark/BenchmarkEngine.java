package com.navis.bkacs.benchmark;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BenchmarkEngine {
    private BenchmarkEngine() {
    }

    public static Measurement measure(
            Session session,
            Clock clock,
            int warmupIterations,
            int measurementIterations
    ) throws Exception {
        if (session == null || clock == null) {
            throw new IllegalArgumentException("Benchmark session and clock are required");
        }
        if (warmupIterations < 0 || measurementIterations <= 0) {
            throw new IllegalArgumentException("Iteration counts must be positive");
        }
        for (int index = 0; index < warmupIterations; index++) {
            session.prepare();
            session.run();
            session.finish();
        }
        List<Double> latencyMs = new ArrayList<>(measurementIterations);
        for (int index = 0; index < measurementIterations; index++) {
            session.prepare();
            long started = clock.elapsedRealtimeNanos();
            session.run();
            long completed = clock.elapsedRealtimeNanos();
            session.finish();
            latencyMs.add((completed - started) / 1_000_000.0);
        }
        return new Measurement(latencyMs);
    }

    public interface Session {
        default void prepare() throws Exception {
        }

        void run() throws Exception;

        default void finish() throws Exception {
        }
    }

    public interface Clock {
        long elapsedRealtimeNanos();
    }

    public static final class Measurement {
        public final List<Double> latencyMs;

        private Measurement(List<Double> latencyMs) {
            this.latencyMs = Collections.unmodifiableList(new ArrayList<>(latencyMs));
        }
    }
}
