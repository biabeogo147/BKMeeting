package com.navis.bkacs.runtime;

public enum RuntimeProvider {
    CPU,
    QNN_HTP,
    QNN_CPU;

    public boolean isQnn() {
        return this == QNN_HTP || this == QNN_CPU;
    }
}
