package com.navis.bkacs.asr.audio;

import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;

import com.navis.bkacs.asr.api.RecognizerConfig;

public class AudioPreprocessor {
    private final RecognizerConfig.PreprocessConfig config;
    private AcousticEchoCanceler aec;
    private NoiseSuppressor ns;
    private AutomaticGainControl agc;

    public AudioPreprocessor(RecognizerConfig.PreprocessConfig config) {
        this.config = config;
    }

    public void attach(int audioSessionId) {
        if (config.enableAec && AcousticEchoCanceler.isAvailable()) {
            aec = AcousticEchoCanceler.create(audioSessionId);
            if (aec != null) {
                aec.setEnabled(true);
            }
        }
        if (config.enableNs && NoiseSuppressor.isAvailable()) {
            ns = NoiseSuppressor.create(audioSessionId);
            if (ns != null) {
                ns.setEnabled(true);
            }
        }
        if (config.enableAgc && AutomaticGainControl.isAvailable()) {
            agc = AutomaticGainControl.create(audioSessionId);
            if (agc != null) {
                agc.setEnabled(true);
            }
        }
    }

    public AudioFrame process(AudioFrame frame) {
        return frame;
    }

    public void release() {
        if (aec != null) {
            aec.release();
            aec = null;
        }
        if (ns != null) {
            ns.release();
            ns = null;
        }
        if (agc != null) {
            agc.release();
            agc = null;
        }
    }
}
