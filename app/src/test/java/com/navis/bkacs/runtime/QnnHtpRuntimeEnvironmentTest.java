package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

public class QnnHtpRuntimeEnvironmentTest {
    @Test
    public void buildAdspLibraryPathIncludesVendorFallbacks() {
        String path = QnnHtpRuntimeEnvironment.buildAdspLibraryPath("/data/user/0/com.navis.bkacs/files/qnn/hexagon");

        Assert.assertEquals(
                "/data/user/0/com.navis.bkacs/files/qnn/hexagon;/vendor/dsp/cdsp;/vendor/lib/rfsa/adsp;/system/lib/rfsa/adsp;/dsp",
                path
        );
    }

    @Test
    public void buildLdLibraryPathPrefixesNativeAndExtractedDirectories() {
        String path = QnnHtpRuntimeEnvironment.buildLdLibraryPath(
                "/data/app/~~hash/lib/arm64",
                "/data/user/0/com.navis.bkacs/files/qnn/hexagon",
                "/system/lib64"
        );

        Assert.assertEquals(
                "/data/app/~~hash/lib/arm64:/data/user/0/com.navis.bkacs/files/qnn/hexagon:/vendor/dsp/cdsp:/vendor/lib64:/system/lib64",
                path
        );
    }

    @Test
    public void requiresPreparationOnlyForHtpExecutionModes() {
        Assert.assertFalse(QnnHtpRuntimeEnvironment.requiresPreparation(new RuntimeConfig()));
        Assert.assertFalse(QnnHtpRuntimeEnvironment.requiresPreparation(
                new RuntimeConfig(ExecutionMode.QNN_CPU_TEST, "cpu", "balanced", false)
        ));
        Assert.assertTrue(QnnHtpRuntimeEnvironment.requiresPreparation(
                new RuntimeConfig(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, "htp", "balanced", false)
        ));
        Assert.assertTrue(QnnHtpRuntimeEnvironment.requiresPreparation(
                new RuntimeConfig(ExecutionMode.QNN_HTP_STRICT, "htp", "balanced", false)
        ));
    }

    @Test
    public void selectCompanionLibrariesKeepsQnnSystemPrepareAndRequestedArchStubOnly() {
        String[] selected = QnnHtpRuntimeEnvironment.selectCompanionLibraries(new String[]{
                "libQnnHtp.so",
                "libQnnSystem.so",
                "libQnnHtpPrepare.so",
                "libQnnHtpV69Stub.so",
                "libQnnHtpV69CalculatorStub.so",
                "libQnnHtpV68Stub.so",
                "libOther.so"
        }, 69);

        Assert.assertArrayEquals(
                new String[]{
                        "libQnnSystem.so",
                        "libQnnHtpPrepare.so",
                        "libQnnHtpV69Stub.so"
                },
                selected
        );
    }
}
