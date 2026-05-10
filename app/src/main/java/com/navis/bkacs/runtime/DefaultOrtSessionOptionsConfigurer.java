package com.navis.bkacs.runtime;

import ai.onnxruntime.OrtException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;

public final class DefaultOrtSessionOptionsConfigurer implements OrtSessionOptionsConfigurer {
    @Override
    public void addQnn(OrtSessionOptionsAdapter options, Map<String, String> providerOptions) throws OrtException {
        try {
            Method addQnn = options.unwrap().getClass().getMethod("addQnn", Map.class);
            addQnn.invoke(options.unwrap(), providerOptions);
        } catch (NoSuchMethodException error) {
            throw new OrtException("ONNX Runtime Android artifact does not expose SessionOptions.addQnn(Map). "
                    + "Install the custom QNN-enabled ORT Android AAR before using QNN runtime modes.");
        } catch (IllegalAccessException error) {
            throw new OrtException("Cannot access SessionOptions.addQnn(Map): " + error.getMessage());
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof OrtException) {
                throw (OrtException) cause;
            }
            throw new OrtException("SessionOptions.addQnn(Map) failed: "
                    + (cause == null ? error.getMessage() : cause.getMessage()));
        }
    }
}
