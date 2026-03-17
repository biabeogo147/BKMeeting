package com.navis.bkacs.asr.api;

import org.junit.Assert;
import org.junit.Test;

/**
 * Unit tests for RecognizerConfig and its nested configuration classes.
 */
public class RecognizerConfigTest {

    @Test
    public void defaults_areExpected() {
        RecognizerConfig config = new RecognizerConfig();

        // Audio defaults
        Assert.assertEquals(16000, config.audio.sampleRate);
        Assert.assertEquals(1, config.audio.channels);
        Assert.assertEquals(20, config.audio.chunkMs);

        // Pipeline defaults
        Assert.assertTrue(config.pipeline.enableVad);

        // VAD defaults
        Assert.assertEquals(300, config.vad.silenceDurationMs);
        Assert.assertEquals(50, config.vad.speechDurationMs);

        // Inference defaults
        Assert.assertTrue(config.inference.enableTokenTimestamps);
        Assert.assertEquals(200, config.inference.emitPartialIntervalMs);
        Assert.assertEquals(80, config.inference.maxBufferedChunks);
        Assert.assertEquals(2, config.inference.intraOpThreads);
        Assert.assertEquals(1, config.inference.interOpThreads);

        // Model defaults
        Assert.assertEquals("zipformer/fp32", config.model.modelName);
        Assert.assertEquals("zipformer", config.model.assetsModelDir);
        Assert.assertEquals("encoder-epoch-20-avg-10.onnx", config.model.encoderFileName);
        Assert.assertEquals("decoder-epoch-20-avg-10.onnx", config.model.decoderFileName);
        Assert.assertEquals("joiner-epoch-20-avg-10.onnx", config.model.joinerFileName);

        // Preprocess defaults
        Assert.assertFalse(config.preprocess.enableAec);
        Assert.assertFalse(config.preprocess.enableNs);
        Assert.assertFalse(config.preprocess.enableAgc);
    }

    @Test
    public void customValues_preserved() {
        RecognizerConfig.AudioConfig audioConfig = new RecognizerConfig.AudioConfig(
                8000, 1, 10, android.media.MediaRecorder.AudioSource.MIC
        );
        RecognizerConfig.PipelineConfig pipelineConfig = new RecognizerConfig.PipelineConfig(false);
        RecognizerConfig.VadConfig vadConfig = new RecognizerConfig.VadConfig(500, 100);
        RecognizerConfig.InferenceConfig inferenceConfig = new RecognizerConfig.InferenceConfig(
                false, 500, 100, 4, 2
        );
        RecognizerConfig.ModelConfig modelConfig = new RecognizerConfig.ModelConfig(
                "custom/model", "custom", "enc.onnx", "dec.onnx", "join.onnx", "tok.txt", "models"
        );
        RecognizerConfig.PreprocessConfig preprocessConfig = new RecognizerConfig.PreprocessConfig(
                true, true, true
        );

        RecognizerConfig config = new RecognizerConfig(
                audioConfig,
                preprocessConfig,
                pipelineConfig,
                vadConfig,
                inferenceConfig,
                modelConfig,
                new RecognizerConfig.PostProcessConfig()
        );

        Assert.assertEquals(8000, config.audio.sampleRate);
        Assert.assertFalse(config.pipeline.enableVad);
        Assert.assertEquals(500, config.vad.silenceDurationMs);
        Assert.assertEquals(100, config.vad.speechDurationMs);
        Assert.assertFalse(config.inference.enableTokenTimestamps);
        Assert.assertEquals(500, config.inference.emitPartialIntervalMs);
        Assert.assertEquals("custom/model", config.model.modelName);
        Assert.assertTrue(config.preprocess.enableAec);
        Assert.assertTrue(config.preprocess.enableNs);
        Assert.assertTrue(config.preprocess.enableAgc);
    }

    @Test
    public void audioConfig_customConstructor() {
        RecognizerConfig.AudioConfig audio = new RecognizerConfig.AudioConfig(
                22050, 2, 30, android.media.MediaRecorder.AudioSource.CAMCORDER
        );

        Assert.assertEquals(22050, audio.sampleRate);
        Assert.assertEquals(2, audio.channels);
        Assert.assertEquals(30, audio.chunkMs);
    }

    @Test
    public void vadConfig_customConstructor() {
        RecognizerConfig.VadConfig vad = new RecognizerConfig.VadConfig(1000, 200);

        Assert.assertEquals(1000, vad.silenceDurationMs);
        Assert.assertEquals(200, vad.speechDurationMs);
    }

    @Test
    public void inferenceConfig_customConstructor() {
        RecognizerConfig.InferenceConfig inference = new RecognizerConfig.InferenceConfig(
                true, 100, 50, 1, 1
        );

        Assert.assertTrue(inference.enableTokenTimestamps);
        Assert.assertEquals(100, inference.emitPartialIntervalMs);
        Assert.assertEquals(50, inference.maxBufferedChunks);
        Assert.assertEquals(1, inference.intraOpThreads);
        Assert.assertEquals(1, inference.interOpThreads);
    }

    @Test
    public void modelConfig_customConstructor() {
        RecognizerConfig.ModelConfig model = new RecognizerConfig.ModelConfig(
                "test/model",
                "test",
                "encoder.onnx",
                "decoder.onnx",
                "joiner.onnx",
                "bpe.txt",
                "local"
        );

        Assert.assertEquals("test/model", model.modelName);
        Assert.assertEquals("test", model.assetsModelDir);
        Assert.assertEquals("encoder.onnx", model.encoderFileName);
        Assert.assertEquals("decoder.onnx", model.decoderFileName);
        Assert.assertEquals("joiner.onnx", model.joinerFileName);
        Assert.assertEquals("bpe.txt", model.bpeFileName);
        Assert.assertEquals("local", model.localModelSubdir);
    }

    @Test
    public void preprocessConfig_customConstructor() {
        RecognizerConfig.PreprocessConfig preprocess = new RecognizerConfig.PreprocessConfig(
                true, false, true
        );

        Assert.assertTrue(preprocess.enableAec);
        Assert.assertFalse(preprocess.enableNs);
        Assert.assertTrue(preprocess.enableAgc);
    }
}
