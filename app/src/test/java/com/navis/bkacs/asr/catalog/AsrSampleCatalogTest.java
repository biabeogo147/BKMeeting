package com.navis.bkacs.asr.catalog;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class AsrSampleCatalogTest {
    @Test
    public void exposesAllTenApplicationSamplesIndependentlyOfModelIdentity() {
        List<AsrSampleCatalog.SampleOption> options = AsrSampleCatalog.load();

        Assert.assertEquals(10, options.size());
        Assert.assertEquals("speech/sample-1.mp3", options.get(0).assetPath);
        Assert.assertEquals("speech/sample-10.wav", options.get(9).assetPath);
    }
}
