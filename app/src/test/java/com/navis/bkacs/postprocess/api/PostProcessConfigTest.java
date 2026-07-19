package com.navis.bkacs.postprocess.api;

import org.junit.Assert;
import org.junit.Test;

import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.RuntimeConfig;

public class PostProcessConfigTest {
    @Test
    public void defaults_areExpected() {
        PostProcessConfig config = new PostProcessConfig();

        Assert.assertTrue(config.enabled);
        Assert.assertEquals(24, config.windowTokenCount);
        Assert.assertEquals(PostProcessConfig.StrategyConfig.Mode.FULL_TRANSCRIPT, config.strategy.mode);
        Assert.assertEquals(24, config.strategy.tailWindowTokenCount);
        Assert.assertEquals(48, config.strategy.chunkTokenCount);
        Assert.assertEquals(8, config.strategy.chunkOverlapTokenCount);
        Assert.assertEquals(16, config.strategy.fastPromoteTailTokenCount);
        Assert.assertEquals("vpcd", config.model.modelFamily);
        Assert.assertFalse(config.model.isRealtime);
        Assert.assertEquals(ExecutionMode.CPU_ONLY, config.runtime.executionMode);
    }

    @Test
    public void customValues_preserved() {
        PostProcessConfig config = new PostProcessConfig(
                false,
                12,
                new PostProcessConfig.ModelConfig("custom-punctuation", true),
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "burst", true),
                new PostProcessConfig.StrategyConfig(
                        PostProcessConfig.StrategyConfig.Mode.OVERLAP_CHUNKS,
                        12,
                        32,
                        6,
                        10
                )
        );

        Assert.assertFalse(config.enabled);
        Assert.assertEquals(12, config.windowTokenCount);
        Assert.assertEquals(PostProcessConfig.StrategyConfig.Mode.OVERLAP_CHUNKS, config.strategy.mode);
        Assert.assertEquals(12, config.strategy.tailWindowTokenCount);
        Assert.assertEquals(32, config.strategy.chunkTokenCount);
        Assert.assertEquals(6, config.strategy.chunkOverlapTokenCount);
        Assert.assertEquals(10, config.strategy.fastPromoteTailTokenCount);
        Assert.assertEquals("custom-punctuation", config.model.modelFamily);
        Assert.assertTrue(config.model.isRealtime);
        Assert.assertEquals(ExecutionMode.QNN_HTP_STRICT, config.runtime.executionMode);
        Assert.assertEquals("burst", config.runtime.htpPerformanceMode);
    }
}
