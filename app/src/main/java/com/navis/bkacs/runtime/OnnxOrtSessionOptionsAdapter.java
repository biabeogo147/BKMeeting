package com.navis.bkacs.runtime;

import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

final class OnnxOrtSessionOptionsAdapter implements OrtSessionOptionsAdapter {
    private final OrtSession.SessionOptions options;

    OnnxOrtSessionOptionsAdapter() throws OrtException {
        this(new OrtSession.SessionOptions());
    }

    OnnxOrtSessionOptionsAdapter(OrtSession.SessionOptions options) {
        this.options = options;
    }

    @Override
    public void setOptimizationLevel(OrtSession.SessionOptions.OptLevel optLevel) throws OrtException {
        options.setOptimizationLevel(optLevel);
    }

    @Override
    public void setIntraOpNumThreads(int threads) throws OrtException {
        options.setIntraOpNumThreads(threads);
    }

    @Override
    public void setInterOpNumThreads(int threads) throws OrtException {
        options.setInterOpNumThreads(threads);
    }

    @Override
    public void addConfigEntry(String key, String value) throws OrtException {
        options.addConfigEntry(key, value);
    }

    @Override
    public OrtSession.SessionOptions unwrap() {
        return options;
    }
}
