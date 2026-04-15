package com.navis.bkacs.asr.decoder;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.navis.bkacs.modelbundle.ModelBundleManifest;

public final class ZipformerEncoderInputPreparer {
    private static final int DYNAMIC_SHAPE_SENTINEL = -1;

    private ZipformerEncoderInputPreparer() {
    }

    public static int resolveFixedEncoderFrames(ModelBundleManifest manifest) {
        if (manifest == null) {
            return DYNAMIC_SHAPE_SENTINEL;
        }

        int explicitFrames = manifest.metadataInt("fixed_encoder_frames", DYNAMIC_SHAPE_SENTINEL);
        if (explicitFrames > 0) {
            return explicitFrames;
        }

        JsonObject metadata = manifest.metadataObject();
        JsonObject fixedInputShapes = getObject(metadata, "fixed_input_shapes");
        JsonObject encoder = getObject(fixedInputShapes, "encoder");
        JsonArray encoderInputShape = getArray(encoder, "x");
        if (encoderInputShape == null || encoderInputShape.size() < 2) {
            return DYNAMIC_SHAPE_SENTINEL;
        }

        try {
            int shapeFrames = encoderInputShape.get(1).getAsInt();
            return shapeFrames > 0 ? shapeFrames : DYNAMIC_SHAPE_SENTINEL;
        } catch (RuntimeException ignored) {
            return DYNAMIC_SHAPE_SENTINEL;
        }
    }

    public static PreparedEncoderInput prepare(float[][] features, int fixedEncoderFrames) {
        if (features == null || features.length == 0) {
            return new PreparedEncoderInput(new float[1][0][0], new long[]{0L});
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

        return new PreparedEncoderInput(encoderInput, new long[]{numFrames});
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

    private static JsonObject getObject(JsonObject parent, String key) {
        if (parent == null) {
            return null;
        }
        JsonElement element = parent.get(key);
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        return element.getAsJsonObject();
    }

    private static JsonArray getArray(JsonObject parent, String key) {
        if (parent == null) {
            return null;
        }
        JsonElement element = parent.get(key);
        if (element == null || !element.isJsonArray()) {
            return null;
        }
        return element.getAsJsonArray();
    }

    public static final class PreparedEncoderInput {
        public final float[][][] encoderInput;
        public final long[] xLens;

        public PreparedEncoderInput(float[][][] encoderInput, long[] xLens) {
            this.encoderInput = encoderInput;
            this.xLens = xLens;
        }
    }
}
