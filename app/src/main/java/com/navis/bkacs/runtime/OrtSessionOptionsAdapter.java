package com.navis.bkacs.runtime;

import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtLoggingLevel;
import ai.onnxruntime.OrtSession;

public interface OrtSessionOptionsAdapter {
    void setOptimizationLevel(OrtSession.SessionOptions.OptLevel optLevel) throws OrtException;

    void setIntraOpNumThreads(int threads) throws OrtException;

    void setInterOpNumThreads(int threads) throws OrtException;

    void addConfigEntry(String key, String value) throws OrtException;

    void setSessionLogLevel(OrtLoggingLevel logLevel) throws OrtException;

    void setSessionLogVerbosityLevel(int level) throws OrtException;

    OrtSession.SessionOptions unwrap();
}
