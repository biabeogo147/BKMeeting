package com.navis.bkacs.modelartifact;

import java.util.regex.Pattern;

/** One checksummed manifest-v2 component and its provider truth. */
public final class ModelArtifactComponent {
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    public final String role;
    public final String file;
    public final String format;
    public final String precision;
    public final String quantizationEngine;
    public final String quantizationScope;
    public final String executionTarget;
    public final String checksum;

    /**
     * Creates a validated manifest-v2 component.
     *
     * @param role runtime component role
     * @param file repository-relative component path
     * @param format serialized model or support format
     * @param precision component precision truth
     * @param quantizationEngine quantization engine or none
     * @param quantizationScope quantized operator scope or none
     * @param executionTarget CPU or QNN HTP target
     * @param checksum lowercase SHA-256 of component bytes
     */
    public ModelArtifactComponent(
            String role,
            String file,
            String format,
            String precision,
            String quantizationEngine,
            String quantizationScope,
            String executionTarget,
            String checksum
    ) {
        this.role = requireText(role, "role");
        this.file = requireRelativePath(file);
        this.format = requireText(format, "format");
        this.precision = requireText(precision, "precision");
        this.quantizationEngine = requireText(quantizationEngine, "quantization_engine");
        this.quantizationScope = requireText(quantizationScope, "quantization_scope");
        this.executionTarget = requireText(executionTarget, "execution_target");
        this.checksum = requireText(checksum, "checksum");
        if (!SHA256.matcher(this.checksum).matches()) {
            throw new IllegalArgumentException("checksum must be lowercase SHA-256");
        }
    }

    private static String requireText(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(label + " must be non-empty");
        }
        return value.trim();
    }

    private static String requireRelativePath(String value) {
        String path = requireText(value, "file");
        if (path.startsWith("/")
                || path.startsWith("\\")
                || path.contains("\\")
                || path.contains(":")
                || path.equals("..")
                || path.startsWith("../")
                || path.contains("/../")) {
            throw new IllegalArgumentException("component file must be a safe relative path");
        }
        return path;
    }
}
