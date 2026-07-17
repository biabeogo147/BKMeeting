package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.ArrayList;
import java.util.List;

public class BenchmarkEngineTest {
    @Test
    public void excludesWarmupAndSetupFromMeasuredLatency() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        BenchmarkEngine.Session session = () -> calls.incrementAndGet();
        BenchmarkEngine.Clock clock = new BenchmarkEngine.Clock() {
            private long value;

            @Override
            public long elapsedRealtimeNanos() {
                value += 1_000_000L;
                return value;
            }
        };

        BenchmarkEngine.Measurement measurement = BenchmarkEngine.measure(
                session,
                clock,
                10,
                100
        );

        assertEquals(110, calls.get());
        assertEquals(100, measurement.latencyMs.size());
        assertEquals(1.0, measurement.latencyMs.get(0), 0.000001);
    }

    @Test
    public void preparesInputsBeforeStartingEveryTimedObservation() throws Exception {
        List<String> events = new ArrayList<>();
        BenchmarkEngine.Session session = new BenchmarkEngine.Session() {
            @Override
            public void prepare() {
                events.add("prepare");
            }

            @Override
            public void run() {
                events.add("run");
            }

            @Override
            public void finish() {
                events.add("finish");
            }
        };
        BenchmarkEngine.Clock clock = () -> {
            events.add("clock");
            return events.size() * 1_000_000L;
        };

        BenchmarkEngine.measure(session, clock, 0, 1);

        assertEquals(
                java.util.Arrays.asList("prepare", "clock", "run", "clock", "finish"),
                events
        );
    }
}
