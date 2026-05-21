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
        return Arrays.asList(
                new ModelOption(
                        "vietnamese-punc-cap-denorm-v1 (vpcd balanced)",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "models/punctuation/vpcd/vpcd_balanced",
                                "bundle_manifest.json",
                                "models/punctuation/vpcd/vpcd_balanced"
                        ),
                        everyTarget()
                ),
                new ModelOption(
                        "vietnamese-punc-cap-denorm-v1 (qnn fixed 1024x128)",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "models/punctuation/vpcd/qnn_fixed_1024x128",
                                "bundle_manifest.json",
                                "models/punctuation/vpcd/qnn_fixed_1024x128"
                        ),
                        everyTarget()
                ),
                new ModelOption(
                        "vietnamese-punc-cap-denorm-v1 (precompiled qnn onnx)",
                        new PostProcessConfig.ModelConfig(
                                "tourmii/vietnamese-punc-cap-denorm-v1",
                                "models/punctuation/vpcd/precompiled_qnn_onnx",
                                "bundle_manifest.json",
                                "models/punctuation/vpcd/precompiled_qnn_onnx"
                        ),
                        EnumSet.of(RuntimeTargetProfile.ARM64_QNN_PACKAGED)
                )
        );
    }

    public static List<ModelOption> forTarget(RuntimeTargetProfile targetProfile) {
        List<ModelOption> options = all();
        if (targetProfile == null) {
            return options;
        }
        java.util.ArrayList<ModelOption> filtered = new java.util.ArrayList<>();
        for (ModelOption option : options) {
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
