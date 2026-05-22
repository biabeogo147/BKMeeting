package com.navis.bkacs.runtime;

import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class PackagedNativeLibraryExtractorTest {
    @Test
    public void extractsVendorLibraryFromApkLibEntry() throws Exception {
        File tempDirectory = Files.createTempDirectory("apk-native-lib-extractor").toFile();
        try {
            File apkFile = new File(tempDirectory, "test.apk");
            writeApkWithLibrary(apkFile, "lib/arm64-v8a/vendor.qti.hardware.dsp@1.0.so", "stub-dsp");

            File extracted = PackagedNativeLibraryExtractor.extractLibrary(
                    apkFile.getAbsolutePath(),
                    "arm64-v8a",
                    "vendor.qti.hardware.dsp@1.0.so",
                    new File(tempDirectory, "out")
            );

            Assert.assertNotNull(extracted);
            Assert.assertTrue(extracted.isFile());
            Assert.assertArrayEquals(
                    "stub-dsp".getBytes(StandardCharsets.UTF_8),
                    Files.readAllBytes(extracted.toPath())
            );
        } finally {
            deleteRecursively(tempDirectory);
        }
    }

    private static void writeApkWithLibrary(File apkFile, String entryName, String content) throws IOException {
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(new FileOutputStream(apkFile))) {
            zipOutputStream.putNextEntry(new ZipEntry(entryName));
            zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        file.delete();
    }
}
