package com.navis.bkacs.asr.audio;

import be.tarsos.dsp.util.fft.FFT;

/**
 * Log-mel filterbank feature extractor for streaming ASR.
 *
 * Uses TarsosDSP FFT primitives and aligns with:
 * MelSpectrogram(sample_rate=16000, n_fft=400, hop_length=160,
 * win_length=400, n_mels=80, f_min=20, f_max=8000, power=2.0).
 */
public class LogMelFeatureExtractor {
    private static final int SAMPLE_RATE = 16000;
    private static final int N_FFT = 400;
    private static final int HOP_LENGTH = 160;
    private static final int WIN_LENGTH = 400;
    private static final int N_MELS = 80;
    private static final float F_MIN = 20.0f;
    private static final float F_MAX = 8000.0f;
    private static final float EPSILON = 1.0e-10f;

    private final FFT fft;
    private final float[] hannWindow;
    private final float[] melFilterbank;
    private final float[] fftBuffer;
    private final float[] fftAmplitudes;
    private final float[] prevSamples;
    private float[] normalizedSamplesScratch;
    private final float[] powerSpectrumScratch;
    private final float[] melEnergiesScratch;
    private int prevSampleCount;

    public LogMelFeatureExtractor() {
        this.fft = new FFT(N_FFT);
        this.hannWindow = createHannWindow();
        this.melFilterbank = createMelFilterbank();
        this.fftBuffer = new float[N_FFT];
        this.fftAmplitudes = new float[N_FFT / 2];
        this.prevSamples = new float[WIN_LENGTH];
        this.normalizedSamplesScratch = new float[0];
        this.powerSpectrumScratch = new float[(N_FFT / 2) + 1];
        this.melEnergiesScratch = new float[N_MELS];
        this.prevSampleCount = 0;
    }

    /**
     * Extract features from audio samples.
     *
     * @param samples 16-bit PCM samples at 16kHz
     * @return Log-mel features [numFrames][N_MELS]
     */
    public float[][] extract(short[] samples) {
        return extract(samples, 0, samples.length);
    }

    public float[][] previewExtract(short[] samples) {
        if (samples == null || samples.length == 0) {
            return new float[0][N_MELS];
        }
        LogMelFeatureExtractor preview = snapshotStreamingState();
        return preview.extract(samples, 0, samples.length);
    }

    /**
     * Extract features with offset and length.
     */
    public float[][] extract(short[] samples, int offset, int length) {
        ensureNormalizedScratchCapacity(length);
        float[] floatSamples = normalizedSamplesScratch;
        for (int i = 0; i < length; i++) {
            floatSamples[i] = samples[offset + i] / 32768.0f;
        }

        int numFrames = 1 + (length + prevSampleCount - WIN_LENGTH) / HOP_LENGTH;
        if (numFrames <= 0) {
            cacheRemaining(floatSamples, length);
            return new float[0][N_MELS];
        }

        float[][] features = new float[numFrames][N_MELS];

        for (int frame = 0; frame < numFrames; frame++) {
            int start = frame * HOP_LENGTH - prevSampleCount;

            for (int i = 0; i < WIN_LENGTH; i++) {
                int sampleIdx = start + i;
                if (sampleIdx < 0 && -sampleIdx <= prevSampleCount) {
                    fftBuffer[i] = prevSamples[prevSampleCount + sampleIdx] * hannWindow[i];
                } else if (sampleIdx >= 0 && sampleIdx < length) {
                    fftBuffer[i] = floatSamples[sampleIdx] * hannWindow[i];
                } else {
                    fftBuffer[i] = 0.0f;
                }
            }

            fft.forwardTransform(fftBuffer);
            fft.modulus(fftBuffer, fftAmplitudes);

            // power=2.0 => power spectrum
            int nFreq = N_FFT / 2 + 1;
            powerSpectrumScratch[0] = fftAmplitudes[0] * fftAmplitudes[0];
            for (int i = 1; i < nFreq - 1; i++) {
                powerSpectrumScratch[i] = fftAmplitudes[i] * fftAmplitudes[i];
            }
            // Nyquist bin can be missing from modulus output, keep safe fallback.
            powerSpectrumScratch[nFreq - 1] = (nFreq - 1 < fftAmplitudes.length)
                    ? fftAmplitudes[nFreq - 1] * fftAmplitudes[nFreq - 1]
                    : 0.0f;

            applyMelFilterbank(powerSpectrumScratch, melEnergiesScratch);
            for (int i = 0; i < N_MELS; i++) {
                features[frame][i] = (float) Math.log(Math.max(EPSILON, melEnergiesScratch[i]));
            }
        }

        int processedSamples = (numFrames - 1) * HOP_LENGTH + WIN_LENGTH - prevSampleCount;
        int remaining = length - processedSamples;
        if (remaining > 0) {
            cacheRemaining(floatSamples, processedSamples, remaining);
        }

        return features;
    }

    /**
     * Reset streaming state. Call this when starting a new segment.
     */
    public void reset() {
        prevSampleCount = 0;
    }

    private LogMelFeatureExtractor snapshotStreamingState() {
        LogMelFeatureExtractor copy = new LogMelFeatureExtractor();
        System.arraycopy(prevSamples, 0, copy.prevSamples, 0, prevSamples.length);
        copy.prevSampleCount = prevSampleCount;
        return copy;
    }

    private void cacheRemaining(float[] samples, int length) {
        cacheRemaining(samples, 0, length);
    }

    private void cacheRemaining(float[] samples, int offset, int length) {
        if (length > WIN_LENGTH) {
            length = WIN_LENGTH;
            offset = samples.length - WIN_LENGTH;
        }
        System.arraycopy(samples, offset, prevSamples, 0, length);
        prevSampleCount = length;
    }

    private void ensureNormalizedScratchCapacity(int requiredLength) {
        if (requiredLength <= normalizedSamplesScratch.length) {
            return;
        }
        normalizedSamplesScratch = new float[requiredLength];
    }

    private void applyMelFilterbank(float[] powerSpectrum, float[] melEnergies) {
        int nFreq = powerSpectrum.length;
        for (int melIdx = 0; melIdx < N_MELS; melIdx++) {
            float sum = 0.0f;
            int base = melIdx * nFreq;
            for (int freqIdx = 0; freqIdx < nFreq; freqIdx++) {
                sum += powerSpectrum[freqIdx] * melFilterbank[base + freqIdx];
            }
            melEnergies[melIdx] = sum;
        }
    }

    private float[] createMelFilterbank() {
        int nFreq = N_FFT / 2 + 1;
        float[] melFB = new float[N_MELS * nFreq];

        float melMin = hzToMel(F_MIN);
        float melMax = hzToMel(F_MAX);
        float melStep = (melMax - melMin) / (N_MELS + 1);

        float[] hzCenters = new float[N_MELS + 2];
        for (int i = 0; i < hzCenters.length; i++) {
            float mel = melMin + i * melStep;
            hzCenters[i] = melToHz(mel);
        }

        for (int melIdx = 0; melIdx < N_MELS; melIdx++) {
            float left = hzCenters[melIdx];
            float center = hzCenters[melIdx + 1];
            float right = hzCenters[melIdx + 2];

            for (int freqIdx = 0; freqIdx < nFreq; freqIdx++) {
                float freq = freqIdx * SAMPLE_RATE / (float) N_FFT;
                float weight;
                if (freq >= left && freq <= center) {
                    weight = (freq - left) / (center - left);
                } else if (freq > center && freq <= right) {
                    weight = (right - freq) / (right - center);
                } else {
                    weight = 0.0f;
                }
                melFB[melIdx * nFreq + freqIdx] = Math.max(0.0f, weight);
            }
        }

        return melFB;
    }

    private float[] createHannWindow() {
        float[] window = new float[WIN_LENGTH];
        for (int i = 0; i < WIN_LENGTH; i++) {
            window[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (WIN_LENGTH - 1)));
        }
        return window;
    }

    private float hzToMel(float hz) {
        return (float) (2595.0 * Math.log10(1.0 + hz / 700.0));
    }

    private float melToHz(float mel) {
        return (float) (700.0 * (Math.pow(10.0, mel / 2595.0) - 1.0));
    }
}
