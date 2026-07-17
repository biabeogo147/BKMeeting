package com.navis.bkacs.postprocess.catalog;

import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class PunctuationModelCatalog {
    private PunctuationModelCatalog() {
    }

    public static List<ModelOption> all() {
        return Arrays.asList(quantizedCpuOption(), fp32CpuOption(), retainedPrecompiledOption());
    }

    public static List<ModelOption> forTarget(RuntimeTargetProfile targetProfile) {
        java.util.ArrayList<ModelOption> filtered = new java.util.ArrayList<>();
        for (ModelOption option : all()) {
            if (option.supports(targetProfile)) {
                filtered.add(option);
            }
        }
        return Collections.unmodifiableList(filtered);
    }

    public static ModelOption requireNamespace(String assetsBundleDir) {
        for (ModelOption option : all()) {
            if (option.config.assetsBundleDir.equals(assetsBundleDir)) {
                return option;
            }
        }
        throw new IllegalArgumentException("Unknown punctuation model namespace: " + assetsBundleDir);
    }

    private static Set<RuntimeTargetProfile> everyTarget() {
        return Collections.unmodifiableSet(EnumSet.of(
                RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64,
                RuntimeTargetProfile.ARM64_CPU_COMPAT,
                RuntimeTargetProfile.ARM64_QNN_PACKAGED,
                RuntimeTargetProfile.UNKNOWN_CPU_ONLY
        ));
    }

    private static ModelOption quantizedCpuOption() {
        return new ModelOption(
                "VPCD INT8 weights/INT16 activations QDQ (CPU)",
                new PostProcessConfig.ModelConfig(
                        "tourmii/vietnamese-punc-cap-denorm-v1",
                        "models/punctuation/vpcd/vpcd_balanced",
                        "bundle_manifest.json",
                        "models/punctuation/vpcd/vpcd_balanced"
                ),
                everyTarget()
        );
    }

    private static ModelOption fp32CpuOption() {
        return new ModelOption(
                "VPCD FP32 (CPU)",
                new PostProcessConfig.ModelConfig(
                        "tourmii/vietnamese-punc-cap-denorm-v1",
                        "models/punctuation/vpcd/fp32",
                        "bundle_manifest.json",
                        "models/punctuation/vpcd/fp32"
                ),
                everyTarget()
        );
    }

    private static ModelOption retainedPrecompiledOption() {
        return new ModelOption(
                "VPCD INT8 weights/INT16 activations encoder MatMul (NPU model + CPU tokenizer/loop)",
                new PostProcessConfig.ModelConfig(
                        "tourmii/vietnamese-punc-cap-denorm-v1",
                        "models/punctuation/vpcd/precompiled_qnn_onnx",
                        "artifact-manifest.json",
                        "models/punctuation/vpcd/precompiled_qnn_onnx"
                ),
                EnumSet.of(RuntimeTargetProfile.ARM64_QNN_PACKAGED)
        );
    }

    public static final class ModelOption {
        public final String displayName;
        public final PostProcessConfig.ModelConfig config;
        public final Set<RuntimeTargetProfile> supportedTargets;

        public ModelOption(String displayName, PostProcessConfig.ModelConfig config, Set<RuntimeTargetProfile> supportedTargets) {
            this.displayName = displayName;
            this.config = config;
            this.supportedTargets = supportedTargets == null
                    ? Collections.emptySet()
                    : Collections.unmodifiableSet(EnumSet.copyOf(supportedTargets));
        }

        public boolean supports(RuntimeTargetProfile targetProfile) {
            return targetProfile == null || supportedTargets.isEmpty() || supportedTargets.contains(targetProfile);
        }

        @Override
        public String toString() {
            return displayName;
        }
    }
}
