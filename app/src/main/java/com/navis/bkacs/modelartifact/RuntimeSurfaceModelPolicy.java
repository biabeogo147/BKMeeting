package com.navis.bkacs.modelartifact;

import com.navis.bkacs.runtime.RuntimeTargetProfile;

/** Selects canonical artifacts from runtime hardware truth rather than UI names. */
public final class RuntimeSurfaceModelPolicy {
    public static final String FP32_CONFIGURATION = "fp32-fixed-shape";
    public static final String NPU_CONFIGURATION = "aimet-int8-int16-encoder-matmul";
    private final ModelArtifactIndex index;

    /**
     * Creates a selection policy backed by one validated model index.
     *
     * @param index canonical repository index
     */
    public RuntimeSurfaceModelPolicy(ModelArtifactIndex index) {
        if (index == null) {
            throw new IllegalArgumentException("Model artifact index is required");
        }
        this.index = index;
    }

    /**
     * Requires the canonical artifact appropriate for a runtime target.
     *
     * @param model canonical model family
     * @param targetProfile detected Android runtime target
     * @return matching canonical artifact descriptor
     */
    public ModelArtifactDescriptor require(
            String model,
            RuntimeTargetProfile targetProfile
    ) {
        boolean npu = targetProfile == RuntimeTargetProfile.ARM64_QNN_PACKAGED;
        String configuration = npu ? NPU_CONFIGURATION : FP32_CONFIGURATION;
        String executionTarget = npu ? "qnn-htp" : "cpu";
        String buildSurface = npu ? "qnnOfficialArm64" : "cpuCompat";
        ModelArtifactDescriptor descriptor = index.find(model, configuration, executionTarget);
        if (descriptor == null || !descriptor.supportsBuildSurface(buildSurface)) {
            throw new IllegalStateException(
                    "Missing canonical " + model + " artifact for " + buildSurface
            );
        }
        return descriptor;
    }
}
