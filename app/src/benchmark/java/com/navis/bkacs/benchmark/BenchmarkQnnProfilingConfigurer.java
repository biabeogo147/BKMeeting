package com.navis.bkacs.benchmark;

import ai.onnxruntime.OrtException;

import com.navis.bkacs.runtime.DefaultOrtSessionOptionsConfigurer;
import com.navis.bkacs.runtime.OrtSessionOptionsAdapter;
import com.navis.bkacs.runtime.OrtSessionOptionsConfigurer;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/** Adds the QNN CSV destination required by benchmark placement profiling. */
final class BenchmarkQnnProfilingConfigurer implements OrtSessionOptionsConfigurer {
    private final File profilingFile;
    private final DefaultOrtSessionOptionsConfigurer delegate =
            new DefaultOrtSessionOptionsConfigurer();

    /** Create a configurer that writes QNN provider profiling to the supplied file. */
    BenchmarkQnnProfilingConfigurer(File profilingFile) {
        if (profilingFile == null) {
            throw new IllegalArgumentException("QNN profiling file is required");
        }
        this.profilingFile = profilingFile;
    }

    /** Add QNN with the required CSV path and return no value. */
    @Override
    public void addQnn(
            OrtSessionOptionsAdapter options,
            Map<String, String> providerOptions
    ) throws OrtException {
        delegate.addQnn(options, withProfilingFilePath(providerOptions, profilingFile));
    }

    /** Return a copied provider-option map containing an absolute profiling CSV path. */
    static Map<String, String> withProfilingFilePath(
            Map<String, String> providerOptions,
            File profilingFile
    ) {
        if (profilingFile == null) {
            throw new IllegalArgumentException("QNN profiling file is required");
        }
        Map<String, String> configured = new LinkedHashMap<>();
        if (providerOptions != null) {
            configured.putAll(providerOptions);
        }
        configured.put("profiling_file_path", profilingFile.getAbsolutePath());
        return configured;
    }
}
