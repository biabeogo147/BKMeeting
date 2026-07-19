package com.navis.bkacs.asr.decoder;

import com.navis.bkacs.modelartifact.AiHubIoContract;
import com.navis.bkacs.modelartifact.ModelArtifactManifest;

public final class ZipformerEncoderInputPreparer {
    private static final int DYNAMIC_SHAPE_SENTINEL = -1;

    private ZipformerEncoderInputPreparer() {
    }

    public static int resolveFixedEncoderFrames(ModelArtifactManifest manifest) {
        if (manifest == null) {
            return DYNAMIC_SHAPE_SENTINEL;
        }
        return manifest.fixedEncoderFrames > 0
                ? manifest.fixedEncoderFrames
                : DYNAMIC_SHAPE_SENTINEL;
    }

    public static PreparedEncoderInput prepare(float[][] features, int fixedEncoderFrames) {
        return prepare(features, fixedEncoderFrames, AiHubIoContract.none());
    }

    public static PreparedEncoderInput prepare(
            float[][] features,
            int fixedEncoderFrames,
            AiHubIoContract aiHubIoContract
    ) {
        if (features == null || features.length == 0) {
            return new PreparedEncoderInput(
                    new float[1][0][0],
                    new long[]{0L},
                    requiresInt32XLens(aiHubIoContract) ? new int[]{0} : new long[]{0L}
            );
        }

        int numFrames = features.length;
        int numBins = requireFeatureDim(features[0]);
        validateFeatureRows(features, numBins);

        if (fixedEncoderFrames > 0 && numFrames > fixedEncoderFrames) {
            throw new IllegalArgumentException(
                    "Input frame count "
                            + numFrames
                            + " exceeds fixed encoder frame shape "
                            + fixedEncoderFrames
            );
        }

        int targetFrames = fixedEncoderFrames > 0 ? fixedEncoderFrames : numFrames;
        float[][][] encoderInput = new float[1][targetFrames][numBins];
        for (int frameIndex = 0; frameIndex < numFrames; frameIndex++) {
            System.arraycopy(features[frameIndex], 0, encoderInput[0][frameIndex], 0, numBins);
        }

        long[] xLens = new long[]{numFrames};
        Object xLensTensorData = requiresInt32XLens(aiHubIoContract)
                ? new int[]{numFrames}
                : xLens;
        return new PreparedEncoderInput(encoderInput, xLens, xLensTensorData);
    }

    private static boolean requiresInt32XLens(AiHubIoContract aiHubIoContract) {
        return aiHubIoContract != null && aiHubIoContract.requiresInt32Input("x_lens");
    }

    private static int requireFeatureDim(float[] row) {
        if (row == null || row.length == 0) {
            throw new IllegalArgumentException("Encoder features must contain at least one mel bin");
        }
        return row.length;
    }

    private static void validateFeatureRows(float[][] features, int expectedBins) {
        for (int index = 0; index < features.length; index++) {
            float[] row = features[index];
            if (row == null) {
                throw new IllegalArgumentException("Encoder feature row " + index + " is null");
            }
            if (row.length != expectedBins) {
                throw new IllegalArgumentException(
                        "Encoder feature row "
                                + index
                                + " has "
                                + row.length
                                + " bins, expected "
                                + expectedBins
                );
            }
        }
    }

    public static final class PreparedEncoderInput {
        public final float[][][] encoderInput;
        public final long[] xLens;
        public final Object xLensTensorData;

        public PreparedEncoderInput(float[][][] encoderInput, long[] xLens, Object xLensTensorData) {
            this.encoderInput = encoderInput;
            this.xLens = xLens;
            this.xLensTensorData = xLensTensorData;
        }
    }
}
