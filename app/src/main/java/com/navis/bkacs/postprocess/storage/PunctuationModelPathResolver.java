package com.navis.bkacs.postprocess.storage;

import android.content.Context;

import com.navis.bkacs.modelartifact.ModelArtifactDescriptor;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;
import com.navis.bkacs.modelartifact.ModelArtifactRepository;
import com.navis.bkacs.modelartifact.ResolvedModelArtifact;
import com.navis.bkacs.modelartifact.AiHubIoContract;
import com.navis.bkacs.postprocess.api.PostProcessConfig;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import java.io.File;
import java.io.IOException;

/** Resolves VPCD components from the canonical model repository. */
public class PunctuationModelPathResolver {
    private final PostProcessConfig.ModelConfig modelConfig;
    private final ArtifactResolver artifactResolver;

    /**
     * Creates a resolver for the runtime surface detected on the device.
     *
     * @param context Android application context
     * @param modelConfig canonical punctuation model family
     */
    public PunctuationModelPathResolver(
            Context context,
            PostProcessConfig.ModelConfig modelConfig
    ) {
        this(modelConfig, createArtifactResolver(context));
    }

    PunctuationModelPathResolver(
            PostProcessConfig.ModelConfig modelConfig,
            ArtifactResolver artifactResolver
    ) {
        this.modelConfig = modelConfig;
        this.artifactResolver = artifactResolver;
    }

    /**
     * Resolves checksummed local paths for the selected VPCD artifact.
     *
     * @return canonical VPCD component paths and manifest truth
     * @throws Exception when repository resolution or a required role fails
     */
    public ResolvedModelPaths resolveModelPaths() throws Exception {
        if (modelConfig == null || modelConfig.modelFamily == null) {
            throw new IOException("Punctuation model config is missing");
        }
        if (artifactResolver == null) {
            throw new IOException("Punctuation artifact repository is unavailable");
        }
        return ResolvedModelPaths.fromArtifact(
                artifactResolver.resolve(modelConfig.modelFamily)
        );
    }

    private static ArtifactResolver createArtifactResolver(Context context) {
        Context application = context == null ? null : context.getApplicationContext();
        if (application == null) {
            return null;
        }
        ModelArtifactRepository repository = new ModelArtifactRepository(application);
        RuntimeTargetProfile target = new RuntimeEnvironmentDetector().detect();
        return model -> repository.resolve(model, target);
    }

    /** Local component paths plus artifact identity and provider metadata. */
    public static final class ResolvedModelPaths {
        public final ModelArtifactDescriptor descriptor;
        public final ModelArtifactManifest artifactManifest;
        public final String modelPath;
        public final String tokenizerEncodePath;
        public final String tokenizerDecodePath;
        public final String tokenizerToModelIdMapPath;
        public final String modelToTokenizerIdMapPath;
        public final String modelExternalDataPath;
        public final AiHubIoContract aiHubIoContract;

        private ResolvedModelPaths(
                ModelArtifactDescriptor descriptor,
                ModelArtifactManifest artifactManifest,
                String modelPath,
                String tokenizerEncodePath,
                String tokenizerDecodePath,
                String tokenizerToModelIdMapPath,
                String modelToTokenizerIdMapPath,
                String modelExternalDataPath,
                AiHubIoContract aiHubIoContract
        ) {
            this.descriptor = descriptor;
            this.artifactManifest = artifactManifest;
            this.modelPath = modelPath;
            this.tokenizerEncodePath = tokenizerEncodePath;
            this.tokenizerDecodePath = tokenizerDecodePath;
            this.tokenizerToModelIdMapPath = tokenizerToModelIdMapPath;
            this.modelToTokenizerIdMapPath = modelToTokenizerIdMapPath;
            this.modelExternalDataPath = modelExternalDataPath;
            this.aiHubIoContract = aiHubIoContract == null
                    ? AiHubIoContract.none()
                    : aiHubIoContract;
        }

        /**
         * Converts one resolved repository artifact into punctuation runtime paths.
         *
         * @param artifact checksummed canonical VPCD artifact
         * @return required punctuation component paths
         */
        static ResolvedModelPaths fromArtifact(ResolvedModelArtifact artifact) {
            if (artifact == null) {
                throw new IllegalArgumentException("Resolved punctuation artifact is missing");
            }
            return new ResolvedModelPaths(
                    artifact.descriptor,
                    artifact.manifest,
                    artifact.requireComponent("model").getAbsolutePath(),
                    artifact.requireComponent("tokenizer_encode").getAbsolutePath(),
                    artifact.requireComponent("tokenizer_decode").getAbsolutePath(),
                    artifact.requireComponent("tokenizer_to_model_id_map").getAbsolutePath(),
                    artifact.requireComponent("model_to_tokenizer_id_map").getAbsolutePath(),
                    optionalPath(artifact, "model_external_data"),
                    artifact.manifest.ioContract
            );
        }

        private static String optionalPath(ResolvedModelArtifact artifact, String role) {
            File component = artifact.componentFiles.get(role);
            return component == null ? null : component.getAbsolutePath();
        }
    }

    interface ArtifactResolver {
        /**
         * Resolves one canonical artifact family for the active runtime surface.
         *
         * @param modelFamily canonical model family
         * @return checksummed local artifact
         * @throws Exception when repository resolution fails
         */
        ResolvedModelArtifact resolve(String modelFamily) throws Exception;
    }
}
