package com.navis.bkacs.runtime;

import ai.onnxruntime.OrtException;
import com.navis.bkacs.asr.api.AsrConfig;

import org.junit.Assert;
import org.junit.Test;

import java.util.Map;

public class OrtSessionOptionsFactoryTest {
    @Test
    public void cpuProviderDoesNotAddQnnProvider() throws Exception {
        CapturingConfigurer configurer = new CapturingConfigurer();
        OrtSessionOptionsFactory factory = new OrtSessionOptionsFactory(configurer, mockedOptions());

        OrtSessionOptionsAdapter options = factory.create(
                RuntimeProvider.CPU,
                false,
                new RuntimeConfig(),
                new AsrConfig.InferenceConfig(false, 200, 80, 2, 1)
        );

        Assert.assertNotNull(options);
        Assert.assertFalse(configurer.addQnnCalled);
    }

    @Test
    public void qnnProviderAddsQnnOptionsThroughConfigurer() throws Exception {
        CapturingConfigurer configurer = new CapturingConfigurer();
        OrtSessionOptionsFactory factory = new OrtSessionOptionsFactory(configurer, mockedOptions());
        RuntimeConfig runtimeConfig = new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false);

        OrtSessionOptionsAdapter options = factory.create(
                RuntimeProvider.QNN_HTP,
                false,
                runtimeConfig,
                new AsrConfig.InferenceConfig(false, 200, 80, 2, 1)
        );

        Assert.assertNotNull(options);
        Assert.assertTrue(configurer.addQnnCalled);
        Assert.assertEquals("libQnnHtp.so", configurer.providerOptions.get("backend_path"));
        Assert.assertFalse(configurer.providerOptions.containsKey("backend_type"));
        Assert.assertEquals("balanced", configurer.providerOptions.get("htp_performance_mode"));
        Assert.assertEquals("0", configurer.providerOptions.get("offload_graph_io_quantization"));
    }

    @Test
    public void officialQnnSurfaceUsesDirectBackendSonameWithoutPreparedLibraryPath() throws Exception {
        CapturingConfigurer configurer = new CapturingConfigurer();
        OrtSessionOptionsFactory factory = new OrtSessionOptionsFactory(configurer, mockedOptions());

        factory.create(
                RuntimeProvider.QNN_HTP,
                true,
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false),
                new AsrConfig.InferenceConfig(false, 200, 80, 2, 1)
        );

        Assert.assertEquals("libQnnHtp.so", configurer.providerOptions.get("backend_path"));
    }

    @Test
    public void strictQnnStillAddsQnnProvider() throws Exception {
        CapturingConfigurer configurer = new CapturingConfigurer();
        OrtSessionOptionsFactory factory = new OrtSessionOptionsFactory(configurer, mockedOptions());

        OrtSessionOptionsAdapter options = factory.create(
                RuntimeProvider.QNN_HTP,
                true,
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false),
                new AsrConfig.InferenceConfig(false, 200, 80, 2, 1)
        );

        Assert.assertNotNull(options);
        Assert.assertTrue(configurer.addQnnCalled);
    }

    @Test
    public void runtimeConfigAppliesSessionLogControls() throws Exception {
        CapturingConfigurer configurer = new CapturingConfigurer();
        FakeOptions fakeOptions = new FakeOptions();
        OrtSessionOptionsFactory factory = new OrtSessionOptionsFactory(configurer, () -> fakeOptions);

        factory.create(
                RuntimeProvider.QNN_HTP,
                true,
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false, "verbose", 4),
                new AsrConfig.InferenceConfig(false, 200, 80, 2, 1)
        );

        Assert.assertEquals(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_VERBOSE, fakeOptions.logLevel);
        Assert.assertEquals(4, fakeOptions.logVerbosityLevel);
    }

    private static final class CapturingConfigurer implements OrtSessionOptionsConfigurer {
        private boolean addQnnCalled;
        private Map<String, String> providerOptions;

        @Override
        public void addQnn(OrtSessionOptionsAdapter options, Map<String, String> providerOptions) throws OrtException {
            this.addQnnCalled = true;
            this.providerOptions = providerOptions;
        }
    }

    private static OrtSessionOptionsFactory.SessionOptionsCreator mockedOptions() {
        return FakeOptions::new;
    }

    private static final class FakeOptions implements OrtSessionOptionsAdapter {
        private ai.onnxruntime.OrtLoggingLevel logLevel;
        private int logVerbosityLevel;

        @Override
        public void setOptimizationLevel(ai.onnxruntime.OrtSession.SessionOptions.OptLevel optLevel) {
        }

        @Override
        public void setIntraOpNumThreads(int threads) {
        }

        @Override
        public void setInterOpNumThreads(int threads) {
        }

        @Override
        public void addConfigEntry(String key, String value) {
        }

        @Override
        public void setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel logLevel) {
            this.logLevel = logLevel;
        }

        @Override
        public void setSessionLogVerbosityLevel(int level) {
            this.logVerbosityLevel = level;
        }

        @Override
        public ai.onnxruntime.OrtSession.SessionOptions unwrap() {
            return null;
        }
    }
}
