package com.navis.bkacs.asr.storage;

import android.content.Context;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.modelartifact.ModelArtifactDescriptor;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;
import com.navis.bkacs.modelartifact.ModelArtifactRepository;
import com.navis.bkacs.modelartifact.ResolvedModelArtifact;
import com.navis.bkacs.modelartifact.AiHubIoContract;
import com.navis.bkacs.runtime.RuntimeEnvironmentDetector;
import com.navis.bkacs.runtime.RuntimeTargetProfile;

import java.io.File;
import java.io.IOException;

/** Resolves Zipformer components from the canonical model repository. */
public class ModelPathResolver {
    private final AsrConfig.ModelConfig modelConfig;
    private final ArtifactResolver artifactResolver;

    /**
     * Creates a resolver for the runtime surface detected on the device.
     *
     * @param context Android application context
     * @param modelConfig canonical ASR model family
     */
    public ModelPathResolver(Context context, AsrConfig.ModelConfig modelConfig) {
        this(modelConfig, createArtifactResolver(context));
    }

    ModelPathResolver(
            AsrConfig.ModelConfig modelConfig,
            ArtifactResolver artifactResolver
    ) {
        this.modelConfig = modelConfig;
        this.artifactResolver = artifactResolver;
    }

    /**
     * Resolves checksummed local paths for the selected Zipformer artifact.
     *
     * @return canonical Zipformer component paths and manifest truth
     * @throws IOException when repository resolution or a required role fails
     */
    public ResolvedModelPaths resolveModelPaths() throws IOException {
        if (modelConfig == null || modelConfig.modelFamily == null) {
            throw new IOException("ASR model config is missing");
        }
        if (artifactResolver == null) {
            throw new IOException("ASR artifact repository is unavailable");
        }
        try {
            return ResolvedModelPaths.fromArtifact(artifactResolver.resolve(modelConfig.modelFamily));
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException(
                    "Failed to resolve canonical ASR artifact for " + modelConfig.modelFamily,
                    error
            );
        }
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
        public final String encoderPath;
        public final String decoderPath;
        public final String joinerPath;
        public final String tokensPath;
        public final String encoderExternalDataPath;
        public final AiHubIoContract aiHubIoContract;

        private ResolvedModelPaths(
                ModelArtifactDescriptor descriptor,
                ModelArtifactManifest artifactManifest,
                String encoderPath,
                String decoderPath,
                String joinerPath,
                String tokensPath,
                String encoderExternalDataPath,
                AiHubIoContract aiHubIoContract
        ) {
            this.descriptor = descriptor;
            this.artifactManifest = artifactManifest;
            this.encoderPath = encoderPath;
            this.decoderPath = decoderPath;
            this.joinerPath = joinerPath;
            this.tokensPath = tokensPath;
            this.encoderExternalDataPath = encoderExternalDataPath;
            this.aiHubIoContract = aiHubIoContract == null
                    ? AiHubIoContract.none()
                    : aiHubIoContract;
        }

        /**
         * Converts one resolved repository artifact into ASR runtime paths.
         *
         * @param artifact checksummed canonical Zipformer artifact
         * @return required ASR component paths
         */
        static ResolvedModelPaths fromArtifact(ResolvedModelArtifact artifact) {
            if (artifact == null) {
                throw new IllegalArgumentException("Resolved ASR artifact is missing");
            }
            return new ResolvedModelPaths(
                    artifact.descriptor,
                    artifact.manifest,
                    artifact.requireComponent("encoder").getAbsolutePath(),
                    artifact.requireComponent("decoder").getAbsolutePath(),
                    artifact.requireComponent("joiner").getAbsolutePath(),
                    artifact.requireComponent("tokens").getAbsolutePath(),
                    optionalPath(artifact, "encoder_external_data"),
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
