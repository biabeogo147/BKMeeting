package com.navis.bkacs.runtime;

import android.os.Bundle;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class BenchmarkConfigOverridesTest {
    @Test
    public void hasPostProcessOverrides_detectsVcpdKeys() {
        Bundle arguments = new Bundle();
        arguments.putString("vpcd.model.namespace", "models/punctuation/vpcd/precompiled_qnn_onnx");

        Assert.assertTrue(BenchmarkConfigOverrides.hasPostProcessOverrides(arguments));
        Assert.assertFalse(BenchmarkConfigOverrides.hasPostProcessOverrides(new Bundle()));
        Assert.assertFalse(BenchmarkConfigOverrides.hasPostProcessOverrides(null));
    }

    @Test
    public void readModelAndStrategyConfig_parseExplicitOverrideValues() {
        Bundle arguments = new Bundle();
        arguments.putString("vpcd.model.name", "tourmii/vietnamese-punc-cap-denorm-v1");
        arguments.putString("vpcd.model.displayName", "VPCD tail-window 12");
        arguments.putString("vpcd.model.namespace", "models/punctuation/vpcd/precompiled_qnn_onnx");
        arguments.putString("vpcd.model.localSubdir", "models/punctuation/vpcd/precompiled_qnn_onnx");
        arguments.putString("vpcd.model.manifest", "bundle_manifest.json");
        arguments.putString("vpcd.model.isRealtime", "false");
        arguments.putString("vpcd.strategy.mode", "TAIL_WINDOW");
        arguments.putString("vpcd.strategy.tail", "12");
        arguments.putString("vpcd.strategy.chunk", "24");
        arguments.putString("vpcd.strategy.overlap", "4");
        arguments.putString("vpcd.strategy.fast", "10");

        PostProcessConfig.ModelConfig model = BenchmarkConfigOverrides.readModelConfig(arguments, new PostProcessConfig.ModelConfig());
        PostProcessConfig.StrategyConfig strategy = BenchmarkConfigOverrides.readStrategyConfig(
                arguments,
                PostProcessConfig.StrategyConfig.defaultsForWindow(24)
        );

        Assert.assertEquals("tourmii/vietnamese-punc-cap-denorm-v1", model.modelName);
        Assert.assertEquals("models/punctuation/vpcd/precompiled_qnn_onnx", model.assetsBundleDir);
        Assert.assertEquals("models/punctuation/vpcd/precompiled_qnn_onnx", model.localModelSubdir);
        Assert.assertEquals("bundle_manifest.json", model.bundleManifestFileName);
        Assert.assertFalse(model.isRealtime);
        Assert.assertEquals("VPCD tail-window 12", BenchmarkConfigOverrides.readDisplayName(arguments, "fallback"));
        Assert.assertEquals(PostProcessConfig.StrategyConfig.Mode.TAIL_WINDOW, strategy.mode);
        Assert.assertEquals(12, strategy.tailWindowTokenCount);
        Assert.assertEquals(24, strategy.chunkTokenCount);
        Assert.assertEquals(4, strategy.chunkOverlapTokenCount);
        Assert.assertEquals(10, strategy.fastPromoteTailTokenCount);
    }
}
