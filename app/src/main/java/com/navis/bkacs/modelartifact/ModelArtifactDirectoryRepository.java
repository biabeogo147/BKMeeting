package com.navis.bkacs.modelartifact;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/** Resolves canonical artifacts from an external checksummed repository directory. */
public final class ModelArtifactDirectoryRepository {
    private final File root;

    /**
     * Creates a directory-backed model repository.
     *
     * @param root directory containing model-index.json
     * @throws Exception when the root does not exist
     */
    public ModelArtifactDirectoryRepository(File root) throws Exception {
        this.root = root == null ? null : root.getCanonicalFile();
        if (this.root == null || !this.root.isDirectory()) {
            throw new IllegalArgumentException("Model repository directory is missing");
        }
    }

    /**
     * Resolves one technical configuration and validates every component checksum.
     *
     * @param model canonical model family
     * @param configuration canonical technical configuration
     * @return checksummed local artifact
     * @throws Exception when index, manifest, path, or checksum validation fails
     */
    public ResolvedModelArtifact resolve(
            String model,
            String configuration
    ) throws Exception {
        ModelArtifactIndex index = ModelArtifactIndex.fromJson(
                readText(requireFile("model-index.json"))
        );
        ModelArtifactDescriptor descriptor = index.find(model, configuration);
        if (descriptor == null) {
            throw new IllegalArgumentException(
                    "Model repository does not contain " + model + " " + configuration
            );
        }
        ModelArtifactManifest manifest = ModelArtifactManifest.fromJson(
                readText(requireFile(descriptor.manifestAssetPath))
        );
        if (!descriptor.artifactId.equals(manifest.artifactId)) {
            throw new IllegalStateException(
                    "Model index and manifest artifact IDs differ"
            );
        }
        Map<String, File> components = new LinkedHashMap<>();
        for (ModelArtifactComponent component : manifest.components.values()) {
            File file = requireFile(component.file);
            if (!component.checksum.equals(sha256(file))) {
                throw new IllegalStateException(
                        "Model component checksum mismatch for " + component.role
                );
            }
            components.put(component.role, file);
        }
        return new ResolvedModelArtifact(descriptor, manifest, components);
    }

    private File requireFile(String relative) throws Exception {
        File file = new File(root, relative).getCanonicalFile();
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile()) {
            throw new IllegalArgumentException(
                    "Model repository file is missing or escapes its root: " + relative
            );
        }
        return file;
    }

    private static String readText(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(file.toPath())) {
            byte[] buffer = new byte[1024 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) {
                    digest.update(buffer, 0, read);
                }
            }
        }
        StringBuilder output = new StringBuilder();
        for (byte value : digest.digest()) {
            output.append(String.format("%02x", value & 0xff));
        }
        return output.toString();
    }
}
