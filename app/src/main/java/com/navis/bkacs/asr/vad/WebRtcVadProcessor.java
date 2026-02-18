package com.navis.bkacs.asr.vad;

import com.konovalov.vad.webrtc.VadWebRTC;
import com.konovalov.vad.webrtc.config.FrameSize;
import com.konovalov.vad.webrtc.config.Mode;
import com.konovalov.vad.webrtc.config.SampleRate;
import com.navis.bkacs.asr.api.RecognizerConfig;
import com.navis.bkacs.asr.audio.AudioFrame;

public class WebRtcVadProcessor implements AutoCloseable {
    private final VadWebRTC vad;
    private boolean inSpeech;

    public WebRtcVadProcessor(RecognizerConfig.VadConfig config) {
        this.vad = new VadWebRTC(
                SampleRate.SAMPLE_RATE_16K,
                FrameSize.FRAME_SIZE_320,
                Mode.VERY_AGGRESSIVE,
                config.speechDurationMs,
                config.silenceDurationMs
        );
    }

    public VadDecision process(AudioFrame frame) {
        boolean speech = vad.isSpeech(frame.samples);
        if (speech) {
            inSpeech = true;
            return VadDecision.SPEECH;
        }

        if (inSpeech) {
            inSpeech = false;
            return VadDecision.END_OF_SEGMENT;
        }
        return VadDecision.NON_SPEECH;
    }

    @Override
    public void close() {
        vad.close();
    }
}
