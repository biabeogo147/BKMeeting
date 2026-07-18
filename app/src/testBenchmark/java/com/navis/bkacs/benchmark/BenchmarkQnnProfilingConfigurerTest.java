package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/** Verifies benchmark-only QNN provider options for placement profiling. */
public class BenchmarkQnnProfilingConfigurerTest {
    /** Return nothing after asserting that a CSV path is added without mutating input. */
    @Test
    public void addsQnnCsvProfilingPathWithoutMutatingBaseOptions() {
        Map<String, String> base = new LinkedHashMap<>();
        base.put("profiling_level", "basic");

        Map<String, String> configured = BenchmarkQnnProfilingConfigurer.withProfilingFilePath(
                base,
                new File("profiles/qnn-placement.csv")
        );

        assertFalse(base.containsKey("profiling_file_path"));
        assertEquals("basic", configured.get("profiling_level"));
        assertEquals(
                new File("profiles/qnn-placement.csv").getAbsolutePath(),
                configured.get("profiling_file_path")
        );
    }
}
