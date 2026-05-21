package com.navis.bkacs.runtime;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class RuntimeEnvironmentSnapshot {
    public final String primaryAbi;
    public final List<String> supportedAbis;
    public final boolean emulator;
    public final boolean qnnPackaged;
    public final String hardware;
    public final String fingerprint;

    public RuntimeEnvironmentSnapshot(
            String primaryAbi,
            String[] supportedAbis,
            boolean emulator,
            boolean qnnPackaged
    ) {
        this(primaryAbi, supportedAbis, emulator, qnnPackaged, "", "");
    }

    public RuntimeEnvironmentSnapshot(
            String primaryAbi,
            String[] supportedAbis,
            boolean emulator,
            boolean qnnPackaged,
            String hardware,
            String fingerprint
    ) {
        this.primaryAbi = blankToEmpty(primaryAbi);
        this.supportedAbis = supportedAbis == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(Arrays.asList(supportedAbis.clone()));
        this.emulator = emulator;
        this.qnnPackaged = qnnPackaged;
        this.hardware = blankToEmpty(hardware);
        this.fingerprint = blankToEmpty(fingerprint);
    }

    private static String blankToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
