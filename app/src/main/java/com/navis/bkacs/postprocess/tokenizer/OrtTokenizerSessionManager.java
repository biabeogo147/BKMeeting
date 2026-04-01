package com.navis.bkacs.postprocess.tokenizer;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.extensions.OrtxPackage;

import com.navis.bkacs.postprocess.storage.PunctuationModelPathResolver;

public class OrtTokenizerSessionManager {
    private OrtEnvironment environment;
    private OrtSession encodeSession;
    private OrtSession decodeSession;

    public synchronized void load(PunctuationModelPathResolver.ResolvedModelPaths paths,
                                  OrtEnvironment ortEnvironment) throws OrtException {
        if (encodeSession != null && decodeSession != null) {
            return;
        }

        environment = ortEnvironment == null ? OrtEnvironment.getEnvironment() : ortEnvironment;
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        options.registerCustomOpLibrary(OrtxPackage.getLibraryPath());
        encodeSession = environment.createSession(paths.tokenizerEncodePath, options);
        decodeSession = environment.createSession(paths.tokenizerDecodePath, options);
    }

    public synchronized OrtEnvironment getEnvironment() {
        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }
        return environment;
    }

    public synchronized OrtSession getEncodeSession() {
        if (encodeSession == null) {
            throw new IllegalStateException("Tokenizer encode session is not loaded");
        }
        return encodeSession;
    }

    public synchronized OrtSession getDecodeSession() {
        if (decodeSession == null) {
            throw new IllegalStateException("Tokenizer decode session is not loaded");
        }
        return decodeSession;
    }

    public synchronized void close() {
        try {
            if (encodeSession != null) {
                encodeSession.close();
            }
        } catch (Exception ignored) {
        }
        encodeSession = null;

        try {
            if (decodeSession != null) {
                decodeSession.close();
            }
        } catch (Exception ignored) {
        }
        decodeSession = null;

        environment = null;
    }
}
