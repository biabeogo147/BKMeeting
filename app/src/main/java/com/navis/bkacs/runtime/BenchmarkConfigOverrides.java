package com.navis.bkacs.runtime;

import android.os.Bundle;

import com.navis.bkacs.postprocess.api.PostProcessConfig;

public final class BenchmarkConfigOverrides {
    private BenchmarkConfigOverrides() {
    }

    public static boolean hasPostProcessOverrides(Bundle arguments) {
        if (arguments == null) {
            return false;
        }
        return arguments.containsKey("vpcd.model.name")
                || arguments.containsKey("vpcd.model.displayName")
                || arguments.containsKey("vpcd.model.namespace")
                || arguments.containsKey("vpcd.model.localSubdir")
                || arguments.containsKey("vpcd.model.manifest")
                || arguments.containsKey("vpcd.model.isRealtime")
                || arguments.containsKey("vpcd.strategy.mode")
                || arguments.containsKey("vpcd.strategy.tail")
                || arguments.containsKey("vpcd.strategy.chunk")
                || arguments.containsKey("vpcd.strategy.overlap")
                || arguments.containsKey("vpcd.strategy.fast");
    }

    public static PostProcessConfig.StrategyConfig readStrategyConfig(Bundle arguments, PostProcessConfig.StrategyConfig fallback) {
        PostProcessConfig.StrategyConfig base = fallback == null
                ? new PostProcessConfig.StrategyConfig()
                : fallback;
        if (arguments == null) {
            return base;
        }
        return new PostProcessConfig.StrategyConfig(
                PostProcessConfig.StrategyConfig.Mode.fromName(
                        arguments.getString("vpcd.strategy.mode", base.mode.name())
                ),
                readInt(arguments, "vpcd.strategy.tail", base.tailWindowTokenCount),
                readInt(arguments, "vpcd.strategy.chunk", base.chunkTokenCount),
                readInt(arguments, "vpcd.strategy.overlap", base.chunkOverlapTokenCount),
                readInt(arguments, "vpcd.strategy.fast", base.fastPromoteTailTokenCount)
        );
    }

    public static PostProcessConfig.ModelConfig readModelConfig(Bundle arguments, PostProcessConfig.ModelConfig fallback) {
        PostProcessConfig.ModelConfig base = fallback == null ? new PostProcessConfig.ModelConfig() : fallback;
        if (arguments == null) {
            return base;
        }

        String namespace = readString(arguments, "vpcd.model.namespace", base.assetsBundleDir);
        String modelName = readString(arguments, "vpcd.model.name", base.modelName);
        String localSubdir = readString(arguments, "vpcd.model.localSubdir", namespace);
        String manifestFileName = readString(arguments, "vpcd.model.manifest", base.bundleManifestFileName);
        boolean isRealtime = readBoolean(arguments, "vpcd.model.isRealtime", base.isRealtime);

        return new PostProcessConfig.ModelConfig(
                modelName,
                namespace,
                manifestFileName,
                localSubdir,
                isRealtime
        );
    }

    public static String readDisplayName(Bundle arguments, String fallback) {
        return readString(arguments, "vpcd.model.displayName", fallback);
    }

    public static String readLabel(Bundle arguments, String fallback) {
        return readString(arguments, "vpcd.label", fallback);
    }

    public static boolean allowQualityDrift(Bundle arguments) {
        return readBoolean(arguments, "vpcd.allowQualityDrift", false);
    }

    private static String readString(Bundle arguments, String key, String fallback) {
        if (arguments == null || !arguments.containsKey(key)) {
            return fallback;
        }
        String value = arguments.getString(key);
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private static int readInt(Bundle arguments, String key, int fallback) {
        if (arguments == null || !arguments.containsKey(key)) {
            return fallback;
        }
        Object rawValue = arguments.get(key);
        if (rawValue instanceof Integer) {
            return (Integer) rawValue;
        }
        String value = arguments.getString(key);
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean readBoolean(Bundle arguments, String key, boolean fallback) {
        if (arguments == null || !arguments.containsKey(key)) {
            return fallback;
        }
        Object rawValue = arguments.get(key);
        if (rawValue instanceof Boolean) {
            return (Boolean) rawValue;
        }
        String value = arguments.getString(key);
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return Boolean.parseBoolean(value.trim());
    }
}
