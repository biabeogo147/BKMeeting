package com.navis.bkacs.postprocess.storage;

import android.content.Context;

import com.navis.bkacs.modelbundle.AiHubIoContract;
import com.navis.bkacs.modelbundle.ModelBundleAssetResolver;
import com.navis.bkacs.modelbundle.ModelBundleConfig;
import com.navis.bkacs.modelbundle.ModelBundleManifest;
import com.navis.bkacs.modelbundle.ModelBundlePaths;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import java.io.IOException;

public class PunctuationModelPathResolver {
    private final PostProcessConfig.ModelConfig modelConfig;
    private final BundleResolver bundleResolver;

    public PunctuationModelPathResolver(Context context, PostProcessConfig.ModelConfig modelConfig) {
        this(
                modelConfig,
                createBundleResolver(context, modelConfig)
        );
    }

    PunctuationModelPathResolver(PostProcessConfig.ModelConfig modelConfig, BundleResolver bundleResolver) {
        this.modelConfig = modelConfig;
        this.bundleResolver = bundleResolver;
    }

    public ResolvedModelPaths resolveModelPaths() throws Exception {
        if (modelConfig == null) {
            throw new IOException("Punctuation model config is missing");
        }
        if (bundleResolver == null) {
            throw new IOException("Punctuation bundle resolver is missing");
        }
        return ResolvedModelPaths.fromBundlePaths(bundleResolver.resolve());
    }

    private static BundleResolver createBundleResolver(Context context, PostProcessConfig.ModelConfig modelConfig) {
        Context appContext = context == null ? null : context.getApplicationContext();
        if (appContext == null || modelConfig == null) {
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

    public static final class ResolvedModelPaths {
        public final String bundleManifestPath;
        public final ModelBundleManifest bundleManifest;
        public final String modelPath;
        public final String tokenizerEncodePath;
        public final String tokenizerDecodePath;
        public final String tokenizerToModelIdMapPath;
        public final String modelToTokenizerIdMapPath;
        public final String modelExternalDataPath;
        public final String ioContractPath;
        public final AiHubIoContract aiHubIoContract;

        public ResolvedModelPaths(
                String bundleManifestPath,
                ModelBundleManifest bundleManifest,
                String modelPath,
                String tokenizerEncodePath,
                String tokenizerDecodePath,
                String tokenizerToModelIdMapPath,
                String modelToTokenizerIdMapPath
        ) {
            this(
                    bundleManifestPath,
                    bundleManifest,
                    modelPath,
                    tokenizerEncodePath,
                    tokenizerDecodePath,
                    tokenizerToModelIdMapPath,
                    modelToTokenizerIdMapPath,
                    null,
                    null,
                    AiHubIoContract.none()
            );
        }

        public ResolvedModelPaths(
                String bundleManifestPath,
                ModelBundleManifest bundleManifest,
                String modelPath,
                String tokenizerEncodePath,
                String tokenizerDecodePath,
                String tokenizerToModelIdMapPath,
                String modelToTokenizerIdMapPath,
                String modelExternalDataPath,
                String ioContractPath,
                AiHubIoContract aiHubIoContract
        ) {
            this.bundleManifestPath = bundleManifestPath;
            this.bundleManifest = bundleManifest;
            this.modelPath = modelPath;
            this.tokenizerEncodePath = tokenizerEncodePath;
            this.tokenizerDecodePath = tokenizerDecodePath;
            this.tokenizerToModelIdMapPath = tokenizerToModelIdMapPath;
            this.modelToTokenizerIdMapPath = modelToTokenizerIdMapPath;
            this.modelExternalDataPath = modelExternalDataPath;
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
                    bundlePaths.requireArtifactPath("model"),
                    bundlePaths.requireArtifactPath("tokenizer_encode"),
                    bundlePaths.requireArtifactPath("tokenizer_decode"),
                    bundlePaths.requireArtifactPath("tokenizer_to_model_id_map"),
                    bundlePaths.requireArtifactPath("model_to_tokenizer_id_map"),
                    bundlePaths.findArtifactPath("model_external_data"),
                    bundlePaths.findArtifactPath("io_contract"),
                    bundlePaths.aiHubIoContract
            );
        }
    }

    interface BundleResolver {
        ModelBundlePaths resolve() throws Exception;
    }
}
