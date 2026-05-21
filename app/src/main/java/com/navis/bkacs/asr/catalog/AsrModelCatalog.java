package com.navis.bkacs.asr.catalog;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class AsrModelCatalog {
    private AsrModelCatalog() {
    }

    public static List<ModelOption> all() {
        return Collections.unmodifiableList(Arrays.asList(
                new ModelOption(
                        "zipformer/fp32",
                        new AsrConfig.ModelConfig(
                                "zipformer/fp32",
                                "models/asr/zipformer/fp32",
                                "bundle_manifest.json",
                                "models/asr/zipformer/fp32"
                        ),
                        everyTarget()
                ),
                new ModelOption(
                        "zipformer/qnn_u16u8",
                        new AsrConfig.ModelConfig(
                                "zipformer/qnn_u16u8",
                                "models/asr/zipformer/qnn_u16u8",
                                "bundle_manifest.json",
                                "models/asr/zipformer/qnn_u16u8"
                        ),
                        everyTarget()
                ),
                new ModelOption(
                        "zipformer/precompiled_qnn_onnx",
                        new AsrConfig.ModelConfig(
                                "zipformer/precompiled_qnn_onnx",
                                "models/asr/zipformer/precompiled_qnn_onnx",
                                "bundle_manifest.json",
                                "models/asr/zipformer/precompiled_qnn_onnx"
                        ),
                        EnumSet.of(RuntimeTargetProfile.ARM64_QNN_PACKAGED)
                )
        ));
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

    public static ModelOption require(String name) {
        for (ModelOption option : all()) {
            if (option.name.equals(name)) {
                return option;
            }
        }
        throw new IllegalArgumentException("Unknown ASR model option: " + name);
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
        public final String name;
        public final AsrConfig.ModelConfig config;
        public final Set<RuntimeTargetProfile> supportedTargets;

        public ModelOption(String name, AsrConfig.ModelConfig config, Set<RuntimeTargetProfile> supportedTargets) {
            this.name = name;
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
            return name;
        }
    }
}
