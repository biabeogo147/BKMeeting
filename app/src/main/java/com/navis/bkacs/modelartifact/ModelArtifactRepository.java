package com.navis.bkacs.modelartifact;

import android.content.Context;

import com.navis.bkacs.runtime.QnnRuntimeBootstrap;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/** Shared checksummed model repository resolver for main and benchmark runtimes. */
public final class ModelArtifactRepository {
    public static final String ASSET_ROOT = "model-repository";

    interface AssetOpener {
        /**
         * Opens one packaged model-repository asset.
         *
         * @param assetPath packaged asset path
         * @return readable asset stream
         * @throws Exception when the asset cannot be opened
         */
        InputStream open(String assetPath) throws Exception;
    }

    private final AssetOpener assetOpener;
    private final File filesDir;

    /**
     * Creates a repository backed by packaged Android assets.
     *
     * @param context Android application context
     */
    public ModelArtifactRepository(Context context) {
        Context application = context == null ? null : context.getApplicationContext();
        if (application == null) {
            throw new IllegalArgumentException("Android context is required");
        }
        QnnRuntimeBootstrap.registerContext(application);
        this.assetOpener = path -> application.getAssets().open(path);
        this.filesDir = application.getFilesDir();
    }

    ModelArtifactRepository(AssetOpener assetOpener, File filesDir) {
        this.assetOpener = assetOpener;
        this.filesDir = filesDir;
    }

    /**
     * Selects and materializes the canonical artifact for one runtime target.
     *
     * @param model canonical model family
     * @param targetProfile detected runtime target
     * @return checksummed local artifact components
     * @throws Exception when index, manifest, component, or checksum validation fails
     */
    public ResolvedModelArtifact resolve(
            String model,
            RuntimeTargetProfile targetProfile
    ) throws Exception {
        ModelArtifactIndex index = ModelArtifactIndex.fromJson(
                readText(assetPath("model-index.json"))
        );
        ModelArtifactDescriptor descriptor =
                new RuntimeSurfaceModelPolicy(index).require(model, targetProfile);
        ModelArtifactManifest manifest = ModelArtifactManifest.fromJson(
                readText(assetPath(descriptor.manifestAssetPath))
        );
        if (!descriptor.artifactId.equals(manifest.artifactId)) {
            throw new IllegalStateException("Model index and manifest artifact IDs differ");
        }
        File localRoot = new File(filesDir, ASSET_ROOT);
        Map<String, File> files = new LinkedHashMap<>();
        for (ModelArtifactComponent component : manifest.components.values()) {
            File destination = new File(localRoot, component.file);
            ensureChecksummedCopy(
                    assetPath(component.file),
                    destination,
                    component.checksum
            );
            files.put(component.role, destination);
        }
        return new ResolvedModelArtifact(descriptor, manifest, files);
    }

    /**
     * Calculates lowercase SHA-256 for test and runtime byte validation.
     *
     * @param bytes bytes to digest
     * @return lowercase SHA-256
     */
    static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return hex(digest.digest(bytes));
        } catch (Exception error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    private void ensureChecksummedCopy(
            String assetPath,
            File destination,
            String expectedChecksum
    ) throws Exception {
        if (destination.isFile() && expectedChecksum.equals(sha256(destination))) {
            return;
        }
        File parent = destination.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IllegalStateException("Cannot create model component directory");
        }
        File partial = new File(parent, destination.getName() + ".partial");
        try (InputStream input = assetOpener.open(assetPath);
             FileOutputStream output = new FileOutputStream(partial)) {
            byte[] buffer = new byte[1024 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) {
                    output.write(buffer, 0, read);
                }
            }
        }
        String actualChecksum = sha256(partial);
        if (!expectedChecksum.equals(actualChecksum)) {
            Files.deleteIfExists(partial.toPath());
            throw new IllegalStateException(
                    "Model component checksum mismatch for " + assetPath
            );
        }
        Files.move(
                partial.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
        );
    }

    private String readText(String assetPath) throws Exception {
        try (InputStream input = assetOpener.open(assetPath);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) {
                    output.write(buffer, 0, read);
                }
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String assetPath(String relativePath) {
        return ASSET_ROOT + "/" + relativePath;
    }

    private static String sha256(File file) {
        try (InputStream input = Files.newInputStream(file.toPath())) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1024 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return hex(digest.digest());
        } catch (Exception error) {
            throw new IllegalStateException("Cannot calculate component checksum", error);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(String.format("%02x", value & 0xff));
        }
        return builder.toString();
    }
}
