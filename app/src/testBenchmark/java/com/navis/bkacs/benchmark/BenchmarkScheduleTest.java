package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BenchmarkScheduleTest {
    @Test
    public void alternatesTwoConfigurationsAcrossThreeRounds() {
        List<BenchmarkSchedule.Run> runs = BenchmarkSchedule.balancedRuns();

        assertEquals(6, runs.size());
        for (String configuration : BenchmarkConfiguration.all()) {
            assertEquals(
                    3,
                    runs.stream()
                            .filter(run -> configuration.equals(run.configuration))
                            .count()
            );
        }
        assertEquals(BenchmarkConfiguration.FP32_CPU, runs.get(0).configuration);
        assertEquals(BenchmarkConfiguration.QNN_HTP_NPU, runs.get(2).configuration);
    }
}
