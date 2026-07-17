package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BenchmarkScheduleTest {
    @Test
    public void rotatesEveryConfigurationThroughEveryOrdinal() {
        List<BenchmarkSchedule.Run> runs = BenchmarkSchedule.balancedRuns();

        assertEquals(9, runs.size());
        for (int ordinal = 1; ordinal <= 3; ordinal++) {
            Set<String> configurations = new HashSet<>();
            for (BenchmarkSchedule.Run run : runs) {
                if (run.ordinal == ordinal) {
                    configurations.add(run.configuration);
                }
            }
            assertEquals(new HashSet<>(BenchmarkConfiguration.all()), configurations);
        }
    }
}
