package com.navis.bkacs.asr.catalog;

import java.util.Collections;
import java.util.List;

/** Stable catalog of the ten audio samples bundled with the main application. */
public final class AsrSampleCatalog {
    private static final List<SampleOption> SAMPLES = Collections.unmodifiableList(List.of(
            new SampleOption("sample-1", "speech/sample-1.mp3", "S01 - sample-1"),
            new SampleOption("sample-2", "speech/sample-2.wav", "S02 - sample-2"),
            new SampleOption("sample-3", "speech/sample-3.wav", "S03 - sample-3"),
            new SampleOption("sample-4", "speech/sample-4.wav", "S04 - sample-4"),
            new SampleOption("sample-5", "speech/sample-5.wav", "S05 - sample-5"),
            new SampleOption("sample-6", "speech/sample-6.wav", "S06 - sample-6"),
            new SampleOption("sample-7", "speech/sample-7.wav", "S07 - sample-7"),
            new SampleOption("sample-8", "speech/sample-8.wav", "S08 - sample-8"),
            new SampleOption("sample-9", "speech/sample-9.wav", "S09 - sample-9"),
            new SampleOption("sample-10", "speech/sample-10.wav", "S10 - sample-10")
    ));

    private AsrSampleCatalog() {
    }

    /**
     * Returns the application sample catalog independently of model packaging.
     *
     * @return immutable ten-sample catalog
     */
    public static List<SampleOption> load() {
        return SAMPLES;
    }

    /** One user-selectable bundled audio sample. */
    public static final class SampleOption {
        public final String sampleId;
        public final String assetPath;
        public final String displayLabel;

        /**
         * Creates one sample selector entry.
         *
         * @param sampleId stable sample identity
         * @param assetPath packaged audio path
         * @param displayLabel user-facing selector label
         */
        public SampleOption(String sampleId, String assetPath, String displayLabel) {
            this.sampleId = sampleId == null ? "" : sampleId;
            this.assetPath = assetPath == null ? "" : assetPath;
            this.displayLabel = displayLabel == null ? "" : displayLabel;
        }

        /**
         * Returns the selector label shown by Android adapters.
         *
         * @return user-facing sample label
         */
        @Override
        public String toString() {
            return displayLabel;
        }
    }
}
