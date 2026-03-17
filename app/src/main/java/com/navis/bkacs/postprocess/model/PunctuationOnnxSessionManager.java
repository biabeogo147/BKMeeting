package com.navis.bkacs.postprocess.model;

import android.util.Log;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;

public class PunctuationOnnxSessionManager {
    private static final String TAG = "PuncOnnxSession";
    private OrtEnvironment environment;
    private OrtSession session;

    public synchronized void load(PunctuationModelPathResolver.ResolvedModelPaths paths) throws OrtException {
        if (session != null) {
            return;
        }
        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }

        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        session = environment.createSession(paths.modelPath, options);
        Log.i(TAG, "Loaded punctuation model: " + paths.modelPath);
        Log.i(TAG, "Punctuation inputs: " + session.getInputInfo().keySet());
        Log.i(TAG, "Punctuation outputs: " + session.getOutputInfo().keySet());
    }

    public synchronized boolean isLoaded() {
        return session != null;
    }

    public synchronized OrtSession getSession() {
        if (session == null) {
            throw new IllegalStateException("Punctuation ONNX session is not loaded");
        }
        return session;
    }

    public synchronized OrtEnvironment getEnvironment() {
        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }
        return environment;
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
