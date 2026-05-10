package com.navis.bkacs.runtime;

import java.util.Locale;

public enum ExecutionMode {
    CPU_ONLY,
    AUTO_QNN_HTP_THEN_CPU,
    QNN_HTP_STRICT,
    QNN_CPU_TEST;

    public static ExecutionMode fromName(String value) {
        if (value == null || value.trim().isEmpty()) {
            return CPU_ONLY;
        }
        try {
            return ExecutionMode.valueOf(value.trim().toUpperCase(Locale.US));
        } catch (IllegalArgumentException ignored) {
            return CPU_ONLY;
        }
    }
}
