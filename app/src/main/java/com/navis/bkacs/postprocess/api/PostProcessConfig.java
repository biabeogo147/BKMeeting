package com.navis.bkacs.postprocess.api;

import com.navis.bkacs.runtime.RuntimeConfig;

public class PostProcessConfig {
    public final boolean enabled;
    public final int windowTokenCount;
    public final ModelConfig model;
    public final RuntimeConfig runtime;
    public final StrategyConfig strategy;

    public PostProcessConfig() {
        this(true, 24, new ModelConfig(), new RuntimeConfig(), null);
    }

    public PostProcessConfig(boolean enabled, int windowTokenCount, ModelConfig model) {
        this(enabled, windowTokenCount, model, new RuntimeConfig(), null);
    }

    public PostProcessConfig(boolean enabled, int windowTokenCount, ModelConfig model, RuntimeConfig runtime) {
        this(enabled, windowTokenCount, model, runtime, null);
    }

    public PostProcessConfig(
            boolean enabled,
            int windowTokenCount,
            ModelConfig model,
            RuntimeConfig runtime,
            StrategyConfig strategy
    ) {
        this.enabled = enabled;
        this.windowTokenCount = windowTokenCount;
        this.model = model == null ? new ModelConfig() : model;
        this.runtime = runtime == null ? new RuntimeConfig() : runtime;
        this.strategy = strategy == null ? StrategyConfig.defaultsForWindow(windowTokenCount) : strategy;
    }

    public static class StrategyConfig {
        public enum Mode {
            FULL_TRANSCRIPT,
            TAIL_WINDOW,
            OVERLAP_CHUNKS,
            FAST_PROMOTE_THEN_REFINE;

            public static Mode fromName(String value) {
                if (value == null || value.trim().isEmpty()) {
                    return FULL_TRANSCRIPT;
                }
                for (Mode mode : values()) {
                    if (mode.name().equalsIgnoreCase(value.trim())) {
                        return mode;
                    }
                }
                return FULL_TRANSCRIPT;
            }
        }

        public final Mode mode;
        public final int tailWindowTokenCount;
        public final int chunkTokenCount;
        public final int chunkOverlapTokenCount;
        public final int fastPromoteTailTokenCount;

        public StrategyConfig() {
            this(Mode.FULL_TRANSCRIPT, 24, 48, 8, 16);
        }

        public StrategyConfig(
                Mode mode,
                int tailWindowTokenCount,
                int chunkTokenCount,
                int chunkOverlapTokenCount,
                int fastPromoteTailTokenCount
        ) {
            this.mode = mode == null ? Mode.FULL_TRANSCRIPT : mode;
            this.tailWindowTokenCount = Math.max(1, tailWindowTokenCount);
            this.chunkTokenCount = Math.max(1, chunkTokenCount);
            this.chunkOverlapTokenCount = Math.max(0, Math.min(chunkOverlapTokenCount, Math.max(0, this.chunkTokenCount - 1)));
            this.fastPromoteTailTokenCount = Math.max(1, fastPromoteTailTokenCount);
        }

        public static StrategyConfig defaultsForWindow(int windowTokenCount) {
            return new StrategyConfig(
                    Mode.FULL_TRANSCRIPT,
                    Math.max(1, windowTokenCount),
                    48,
                    8,
                    16
            );
        }
    }

    public static class ModelConfig {
        public final String modelName;
        public final String assetsBundleDir;
        public final String bundleManifestFileName;
        public final String localModelSubdir;
        public final boolean isRealtime;

        public ModelConfig() {
            this(
                    "tourmii/vietnamese-punc-cap-denorm-v1",
                    "models/punctuation/vpcd/vpcd_balanced",
                    "bundle_manifest.json",
                    "models/punctuation/vpcd/vpcd_balanced",
                    false
            );
        }

        public ModelConfig(
                String modelName,
                String assetsBundleDir,
                String bundleManifestFileName,
                String localModelSubdir
        ) {
            this(modelName, assetsBundleDir, bundleManifestFileName, localModelSubdir, false);
        }

        public ModelConfig(
                String modelName,
                String assetsBundleDir,
                String bundleManifestFileName,
                String localModelSubdir,
                boolean isRealtime
        ) {
            this.modelName = modelName;
            this.assetsBundleDir = assetsBundleDir;
            this.bundleManifestFileName = bundleManifestFileName;
            this.localModelSubdir = localModelSubdir;
            this.isRealtime = isRealtime;
        }
    }
}
