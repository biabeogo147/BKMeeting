package com.navis.bkacs.asr.model;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.asr.api.RecognizerConfig;

public class OnnxSessionManager {
    private OrtEnvironment environment;
    private OrtSession session;

    public synchronized OrtSession load(String modelPath, RecognizerConfig.InferenceConfig config) throws OrtException {
        if (session != null) {
            return session;
        }

        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }

        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        options.setIntraOpNumThreads(config.intraOpThreads);
        options.setInterOpNumThreads(config.interOpThreads);

        session = environment.createSession(modelPath, options);
        return session;
    }

    public synchronized OrtSession getSession() {
        if (session == null) {
            throw new IllegalStateException("ONNX session is not loaded");
        }
        return session;
    }

    public synchronized void close() {
        try {
            if (session != null) {
                session.close();
            }
        } catch (Exception ignored) {
        }
        session = null;

        try {
            if (environment != null) {
                environment.close();
            }
        } catch (Exception ignored) {
        }
        environment = null;
    }
}
