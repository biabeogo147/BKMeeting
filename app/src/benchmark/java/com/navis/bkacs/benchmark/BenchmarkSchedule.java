package com.navis.bkacs.benchmark;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BenchmarkSchedule {
    private BenchmarkSchedule() {
    }

    public static List<Run> balancedRuns() {
        List<String> configurations = BenchmarkConfiguration.all();
        List<Run> runs = new ArrayList<>();
        for (int round = 0; round < 3; round++) {
            for (int ordinal = 0; ordinal < configurations.size(); ordinal++) {
                String configuration = configurations.get((round + ordinal) % configurations.size());
                runs.add(new Run(
                        round + 1,
                        ordinal + 1,
                        configuration,
                        BenchmarkConfiguration.providerFor(configuration)
                ));
            }
        }
        return Collections.unmodifiableList(runs);
    }

    public static final class Run {
        public final int roundIndex;
        public final int ordinal;
        public final String configuration;
        public final String provider;

        public Run(int roundIndex, int ordinal, String configuration, String provider) {
            this.roundIndex = roundIndex;
            this.ordinal = ordinal;
            this.configuration = configuration;
            this.provider = provider;
        }
    }
}
