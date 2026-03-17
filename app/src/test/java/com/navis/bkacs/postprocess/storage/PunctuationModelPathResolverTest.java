package com.navis.bkacs.postprocess.storage;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class PunctuationModelPathResolverTest {
    @Test
    public void buildInstallStamp_includesModelMetadata() {
        PostProcessConfig.ModelConfig modelConfig = new PostProcessConfig.ModelConfig(
                "punc/model",
                "punctuation/punc",
                "onnx/model.onnx",
                "sentencepiece.bpe.model",
                "config.json",
                "models/punctuation/punc"
        );

        String stamp = PunctuationModelPathResolver.buildInstallStamp(123L, modelConfig);

        Assert.assertEquals("123|punc/model|punctuation/punc|onnx/model.onnx|sentencepiece.bpe.model|config.json", stamp);
    }

    @Test
    public void resolveModelPaths_copiesRequiredAndOptionalFiles() throws Exception {
        File filesDir = java.nio.file.Files.createTempDirectory("punc-model-test").toFile();
        AssetManager assetManager = Mockito.mock(AssetManager.class);
        Mockito.when(assetManager.open("vietnamese-punc-cap-denorm-v1/onnx/model.fp32.onnx"))
                .thenReturn(new ByteArrayInputStream("onnx".getBytes(StandardCharsets.UTF_8)));
        Mockito.when(assetManager.open("vietnamese-punc-cap-denorm-v1/sentencepiece.bpe.model"))
                .thenReturn(new ByteArrayInputStream("tokenizer".getBytes(StandardCharsets.UTF_8)));
        Mockito.when(assetManager.open("vietnamese-punc-cap-denorm-v1/config.json"))
                .thenReturn(new ByteArrayInputStream("config".getBytes(StandardCharsets.UTF_8)));

        PackageManager packageManager = Mockito.mock(PackageManager.class);
        PackageInfo packageInfo = new PackageInfo();
        packageInfo.lastUpdateTime = 456L;
        Mockito.when(packageManager.getPackageInfo("com.navis.bkacs", 0)).thenReturn(packageInfo);

        Context context = Mockito.mock(Context.class);
        Mockito.when(context.getApplicationContext()).thenReturn(context);
        Mockito.when(context.getFilesDir()).thenReturn(filesDir);
        Mockito.when(context.getAssets()).thenReturn(assetManager);
        Mockito.when(context.getPackageManager()).thenReturn(packageManager);
        Mockito.when(context.getPackageName()).thenReturn("com.navis.bkacs");

        PunctuationModelPathResolver resolver = new PunctuationModelPathResolver(context, new PostProcessConfig.ModelConfig());
        PunctuationModelPathResolver.ResolvedModelPaths paths = resolver.resolveModelPaths();

        Assert.assertTrue(new File(paths.modelPath).exists());
        Assert.assertTrue(new File(paths.tokenizerPath).exists());
        Assert.assertTrue(new File(paths.configPath).exists());
    }
}
