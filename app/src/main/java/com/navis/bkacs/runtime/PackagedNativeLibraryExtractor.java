package com.navis.bkacs.runtime;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class PackagedNativeLibraryExtractor {
    private static final int BUFFER_SIZE = 8192;

    private PackagedNativeLibraryExtractor() {
    }

    static File extractLibrary(String apkPath, String abi, String libraryName, File outputDirectory)
            throws IOException {
        String entryName = "lib/" + abi + "/" + libraryName;
        try (ZipFile zipFile = new ZipFile(apkPath)) {
            ZipEntry entry = zipFile.getEntry(entryName);
            if (entry == null) {
                return null;
            }
            if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
                throw new IOException("Unable to create native support directory: " + outputDirectory);
            }
            File targetFile = new File(outputDirectory, libraryName);
            long expectedSize = Math.max(0L, entry.getSize());
            if (targetFile.isFile() && targetFile.length() == expectedSize) {
                return targetFile;
            }

            File tempFile = new File(outputDirectory, libraryName + ".tmp");
            try (InputStream inputStream = zipFile.getInputStream(entry);
                 OutputStream outputStream = new FileOutputStream(tempFile)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int read;
                while ((read = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, read);
                }
            }

            if (targetFile.exists() && !targetFile.delete()) {
                throw new IOException("Unable to replace native support library: " + targetFile);
            }
            if (!tempFile.renameTo(targetFile)) {
                throw new IOException("Unable to finalize native support library: " + targetFile);
            }
            return targetFile;
        }
    }
}
