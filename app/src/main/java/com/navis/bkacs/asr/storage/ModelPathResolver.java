package com.navis.bkacs.asr.storage;

import android.content.Context;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelbundle.AiHubIoContract;
import com.navis.bkacs.modelbundle.ModelBundleAssetResolver;
import com.navis.bkacs.modelbundle.ModelBundleConfig;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.modelbundle.ModelBundlePaths;

import java.io.File;
import java.io.IOException;

public class ModelPathResolver {
    private final AsrConfig.ModelConfig modelConfig;
    private final BundleResolver bundleResolver;

    public ModelPathResolver(Context context, AsrConfig.ModelConfig modelConfig) {
        this(modelConfig, createBundleResolver(context, modelConfig));
    }

    ModelPathResolver(Context context, AsrConfig.ModelConfig modelConfig, BundleResolver bundleResolver) {
        this(modelConfig, bundleResolver);
    }

    ModelPathResolver(AsrConfig.ModelConfig modelConfig, BundleResolver bundleResolver) {
        this.modelConfig = modelConfig;
        this.bundleResolver = bundleResolver;
    }

    public ResolvedModelPaths resolveModelPaths() throws IOException {
        if (modelConfig == null) {
            throw new IOException("ASR model config is missing");
        }
        if (modelConfig.isBundleBacked()) {
            if (bundleResolver == null) {
                throw new IOException("ASR bundle resolver is missing");
            }
            try {
                return ResolvedModelPaths.fromBundlePaths(bundleResolver.resolve());
            } catch (IOException error) {
                throw error;
            } catch (Exception error) {
                throw new IOException("Failed to resolve ASR model bundle", error);
            }
        }
        throw new IOException("ASR model config must be bundle-backed");
    }

    private static BundleResolver createBundleResolver(Context context, AsrConfig.ModelConfig modelConfig) {
        Context appContext = context == null ? null : context.getApplicationContext();
        if (appContext == null || modelConfig == null || !modelConfig.isBundleBacked()) {
            return null;
        }

        ModelBundleConfig bundleConfig = new ModelBundleConfig(
                modelConfig.modelName,
                modelConfig.assetsBundleDir,
                modelConfig.bundleManifestFileName,
                modelConfig.localModelSubdir
        );
        ModelBundleAssetResolver assetResolver = new ModelBundleAssetResolver(appContext, bundleConfig);
        return assetResolver::resolve;
    }

    public static String buildInstallStamp(long packageLastUpdateTime, AsrConfig.ModelConfig modelConfig) {
        if (modelConfig == null) {
            return String.valueOf(packageLastUpdateTime);
        }
        if (modelConfig.isBundleBacked()) {
            return packageLastUpdateTime
                    + "|"
                    + modelConfig.modelName
                    + "|"
                    + modelConfig.assetsBundleDir
                    + "|"
                    + modelConfig.bundleManifestFileName
                    + "|"
                    + modelConfig.localModelSubdir;
        }
        return packageLastUpdateTime + "|" + modelConfig.modelName;
    }

    public static final class ResolvedModelPaths {
        public final String bundleManifestPath;
        public final ModelBundleManifest bundleManifest;
        public final String encoderPath;
        public final String decoderPath;
        public final String joinerPath;
        public final String tokensPath;
        public final String encoderExternalDataPath;
        public final String ioContractPath;
        public final AiHubIoContract aiHubIoContract;

        public ResolvedModelPaths(
                String bundleManifestPath,
                ModelBundleManifest bundleManifest,
                String encoderPath,
                String decoderPath,
                String joinerPath,
                String tokensPath
        ) {
            this(
                    bundleManifestPath,
                    bundleManifest,
                    encoderPath,
                    decoderPath,
                    joinerPath,
                    tokensPath,
                    null,
                    null,
                    AiHubIoContract.none()
            );
        }

        public ResolvedModelPaths(
                String bundleManifestPath,
                ModelBundleManifest bundleManifest,
                String encoderPath,
                String decoderPath,
                String joinerPath,
                String tokensPath,
                String encoderExternalDataPath,
                String ioContractPath,
                AiHubIoContract aiHubIoContract
        ) {
            this.bundleManifestPath = bundleManifestPath;
            this.bundleManifest = bundleManifest;
            this.encoderPath = encoderPath;
            this.decoderPath = decoderPath;
            this.joinerPath = joinerPath;
            this.tokensPath = tokensPath;
            this.encoderExternalDataPath = encoderExternalDataPath;
            this.ioContractPath = ioContractPath;
            this.aiHubIoContract = aiHubIoContract == null ? AiHubIoContract.none() : aiHubIoContract;
        }

        static ResolvedModelPaths fromBundlePaths(ModelBundlePaths bundlePaths) {
            if (bundlePaths == null) {
                throw new IllegalArgumentException("Resolved bundle paths are missing");
            }
            return new ResolvedModelPaths(
                    bundlePaths.manifestPath,
                    bundlePaths.manifest,
                    bundlePaths.requireArtifactPath("encoder"),
                    bundlePaths.requireArtifactPath("decoder"),
                    bundlePaths.requireArtifactPath("joiner"),
                    bundlePaths.requireArtifactPath("tokens"),
                    bundlePaths.findArtifactPath("encoder_external_data"),
                    bundlePaths.findArtifactPath("io_contract"),
                    bundlePaths.aiHubIoContract
            );
        }
    }

    interface BundleResolver {
        ModelBundlePaths resolve() throws Exception;
    }
}
