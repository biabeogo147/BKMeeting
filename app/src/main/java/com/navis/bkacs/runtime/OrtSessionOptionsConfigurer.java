package com.navis.bkacs.runtime;

import ai.onnxruntime.OrtException;

import java.util.Map;

public interface OrtSessionOptionsConfigurer {
    void addQnn(OrtSessionOptionsAdapter options, Map<String, String> providerOptions) throws OrtException;
}
