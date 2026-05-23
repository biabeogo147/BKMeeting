package com.navis.bkacs.asr.audio;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.os.Process;

import com.navis.bkacs.asr.api.AsrConfig;

import java.util.concurrent.atomic.AtomicBoolean;

public class MicrophoneCapturer {
    public interface FrameListener {
        void onFrame(AudioFrame frame);
    }

    public interface SessionListener {
        void onAudioSession(int sessionId);
    }

    private final AsrConfig.AudioConfig config;
    private final FrameListener frameListener;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private AudioRecord audioRecord;
    private Thread captureThread;

    public MicrophoneCapturer(AsrConfig.AudioConfig config, FrameListener frameListener) {
        this.config = config;
        this.frameListener = frameListener;
    }

    public void start(SessionListener sessionListener) {
        if (running.get()) {
            return;
        }

        int samplesPerChunk = (config.sampleRate * config.chunkMs) / 1000;
        int minBuffer = AudioRecord.getMinBufferSize(
                config.sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
        );
        int recordBuffer = Math.max(minBuffer, samplesPerChunk * 4);

        audioRecord = new AudioRecord(
                config.audioSource,
                config.sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                recordBuffer
        );

        if (sessionListener != null) {
            sessionListener.onAudioSession(audioRecord.getAudioSessionId());
        }

        running.set(true);
        captureThread = new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            audioRecord.startRecording();
            short[] chunk = new short[samplesPerChunk];
            while (running.get()) {
                int read = audioRecord.read(chunk, 0, chunk.length);
                if (read > 0) {
                    PreparedFrameBuffers prepared = prepareFrameBuffers(chunk, read);
                    chunk = prepared.nextCaptureBuffer;
                    frameListener.onFrame(new AudioFrame(
                            prepared.frameSamples,
                            config.sampleRate,
                            config.channels,
                            System.currentTimeMillis()
                    ));
                }
            }
            audioRecord.stop();
        }, "asr-audio-capture");
        captureThread.start();
    }

    public void stop() {
        running.set(false);
        if (captureThread != null) {
            try {
                captureThread.join(250L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            captureThread = null;
        }
        if (audioRecord != null) {
            audioRecord.release();
            audioRecord = null;
        }
    }

    static PreparedFrameBuffers prepareFrameBuffers(short[] captureBuffer, int read) {
        if (captureBuffer == null || read <= 0) {
            return new PreparedFrameBuffers(new short[0], captureBuffer == null ? new short[0] : captureBuffer);
        }
        if (read >= captureBuffer.length) {
            return new PreparedFrameBuffers(captureBuffer, new short[captureBuffer.length]);
        }
        short[] frameSamples = new short[read];
        System.arraycopy(captureBuffer, 0, frameSamples, 0, read);
        return new PreparedFrameBuffers(frameSamples, captureBuffer);
    }

    static final class PreparedFrameBuffers {
        final short[] frameSamples;
        final short[] nextCaptureBuffer;

        PreparedFrameBuffers(short[] frameSamples, short[] nextCaptureBuffer) {
            this.frameSamples = frameSamples == null ? new short[0] : frameSamples;
            this.nextCaptureBuffer = nextCaptureBuffer == null ? new short[0] : nextCaptureBuffer;
        }
    }
}
