package com.navis.bkacs.asr.ui;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

public class AsrViewModelContractTest {
    @Test
    public void mainUiDoesNotExposeRuntimeModelSelectors() {
        String[] methodNames = Arrays.stream(AsrViewModel.class.getMethods())
                .map(Method::getName)
                .toArray(String[]::new);

        Assert.assertFalse(Arrays.asList(methodNames).contains("selectAsrModel"));
        Assert.assertFalse(Arrays.asList(methodNames).contains("selectPunctuationModel"));
        Assert.assertFalse(Arrays.asList(methodNames).contains("getAsrModelOptions"));
        Assert.assertFalse(Arrays.asList(methodNames).contains("getPunctuationModelOptions"));
    }
}
