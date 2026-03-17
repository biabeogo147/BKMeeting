package com.navis.bkacs.asr.model;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.model.runtime.ModelPathResolver;

public class OnnxSessionManager {
    private OrtEnvironment environment;
    private OrtSession encoderSession;
    private OrtSession decoderSession;
    private OrtSession joinerSession;

    public synchronized void load(ModelPathResolver.ResolvedModelPaths paths, RecognizerConfig.InferenceConfig config) throws OrtException {
        if (encoderSession != null && decoderSession != null && joinerSession != null) {
            return;
        }

        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }

        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        options.setIntraOpNumThreads(config.intraOpThreads);
        options.setInterOpNumThreads(config.interOpThreads);

        encoderSession = environment.createSession(paths.encoderPath, options);
        decoderSession = environment.createSession(paths.decoderPath, options);
        joinerSession = environment.createSession(paths.joinerPath, options);
    }

    public synchronized OrtSession getEncoderSession() {
        if (encoderSession == null) {
            throw new IllegalStateException("ONNX session is not loaded");
        }
        return encoderSession;
    }

    public synchronized OrtSession getDecoderSession() {
        if (decoderSession == null) {
            throw new IllegalStateException("ONNX session is not loaded");
        }
        return decoderSession;
    }

    public synchronized OrtSession getJoinerSession() {
        if (joinerSession == null) {
            throw new IllegalStateException("ONNX session is not loaded");
        }
        return joinerSession;
    }

    public synchronized boolean isLoaded() {
        return encoderSession != null && decoderSession != null && joinerSession != null;
    }

    public synchronized void close() {
        try {
            if (encoderSession != null) {
                encoderSession.close();
            }
        } catch (Exception ignored) {
        }
        encoderSession = null;

        try {
            if (decoderSession != null) {
                decoderSession.close();
            }
        } catch (Exception ignored) {
        }
        decoderSession = null;

        try {
            if (joinerSession != null) {
                joinerSession.close();
            }
        } catch (Exception ignored) {
        }
        joinerSession = null;

        try {
            if (environment != null) {
                environment.close();
            }
        } catch (Exception ignored) {
        }
        environment = null;
    }
}
