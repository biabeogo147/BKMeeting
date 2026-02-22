package com.navis.bkacs.asr.audio;

/**
 * Log-mel filterbank feature extractor for streaming ASR.
 * Converts 16-bit PCM audio to log-mel spectrogram features.
 * Designed for streaming with overlap context management.
 */
public class LogMelFeatureExtractor {
    private static final int SAMPLE_RATE = 16000;
    private static final int N_FFT = 512;
    private static final int N_MELS = 80;
    private static final int HOP_LENGTH = 160;  // 10ms at 16kHz
    private static final int WIN_LENGTH = 400; // 25ms at 16kHz
    private static final float PREEMPH = 0.97f;
    
    private final float[] melFilterbank;
    private final float[] window;
    private final float[] fftBuffer;
    private final float[] prevSamples;
    private int prevSampleCount;
    
    public LogMelFeatureExtractor() {
        this.melFilterbank = createMelFilterbank();
        this.window = createHannWindow();
        this.fftBuffer = new float[N_FFT * 2];
        this.prevSamples = new float[WIN_LENGTH];
        this.prevSampleCount = 0;
    }
    
    /**
     * Extract features from audio samples.
     * @param samples 16-bit PCM samples at 16kHz
     * @return Log-mel features [numFrames][N_MELS]
     */
    public float[][] extract(short[] samples) {
        return extract(samples, 0, samples.length);
    }
    
    /**
     * Extract features with offset and length.
     */
    public float[][] extract(short[] samples, int offset, int length) {
        // Convert to float and apply pre-emphasis
        float[] floatSamples = new float[length];
        for (int i = 0; i < length; i++) {
            float sample = samples[offset + i] / 32768.0f;
            if (i == 0) {
                floatSamples[i] = sample;
            } else {
                floatSamples[i] = sample - PREEMPH * floatSamples[i - 1];
            }
        }
        
        // Calculate number of frames
        int numFrames = 1 + (length + prevSampleCount - WIN_LENGTH) / HOP_LENGTH;
        if (numFrames <= 0) {
            // Not enough samples, cache for next call
            cacheRemaining(floatSamples, length);
            return new float[0][N_MELS];
        }
        
        float[][] features = new float[numFrames][N_MELS];
        
        for (int frame = 0; frame < numFrames; frame++) {
            int start = frame * HOP_LENGTH - prevSampleCount;
            
            // Fill FFT buffer with windowed samples
            for (int i = 0; i < N_FFT; i++) {
                int sampleIdx = start + i;
                if (sampleIdx < 0 && -sampleIdx <= prevSampleCount) {
                    fftBuffer[i] = prevSamples[prevSampleCount + sampleIdx] * window[i];
                } else if (sampleIdx >= 0 && sampleIdx < length) {
                    fftBuffer[i] = floatSamples[sampleIdx] * window[i];
                } else {
                    fftBuffer[i] = 0;
                }
            }
            
            // Compute power spectrum via FFT (using simple DFT for clarity)
            float[] powerSpectrum = computePowerSpectrum(fftBuffer);
            
            // Apply mel filterbank
            float[] melEnergies = applyMelFilterbank(powerSpectrum);
            
            // Log compression
            for (int i = 0; i < N_MELS; i++) {
                features[frame][i] = (float) Math.log(Math.max(1e-10, melEnergies[i]));
            }
        }
        
        // Cache remaining samples for next streaming chunk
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
    
    private float[] computePowerSpectrum(float[] samples) {
        int n = samples.length;
        float[] real = new float[n];
        float[] imag = new float[n];
        System.arraycopy(samples, 0, real, 0, n);
        
        // Cooley-Tukey FFT (iterative)
        int bits = (int) (Math.log(n) / Math.log(2));
        
        // Bit reversal
        for (int i = 0; i < n; i++) {
            int j = Integer.reverse(i) >>> (32 - bits);
            if (j > i) {
                float temp = real[i];
                real[i] = real[j];
                real[j] = temp;
            }
        }
        
        // FFT stages
        for (int stage = 1; stage <= bits; stage++) {
            int m = 1 << stage;
            int m2 = m >> 1;
            for (int k = 0; k < n; k += m) {
                for (int j = 0; j < m2; j++) {
                    double angle = -2 * Math.PI * j / m;
                    float wr = (float) Math.cos(angle);
                    float wi = (float) Math.sin(angle);
                    int u = k + j;
                    int v = u + m2;
                    float tr = wr * real[v] - wi * imag[v];
                    float ti = wr * imag[v] + wi * real[v];
                    real[v] = real[u] - tr;
                    imag[v] = imag[u] - ti;
                    real[u] = real[u] + tr;
                    imag[u] = imag[u] + ti;
                }
            }
        }
        
        // Power spectrum (first half only)
        int nFreq = n / 2 + 1;
        float[] power = new float[nFreq];
        for (int i = 0; i < nFreq; i++) {
            power[i] = (real[i] * real[i] + imag[i] * imag[i]) / n;
        }
        
        return power;
    }
    
    private float[] applyMelFilterbank(float[] powerSpectrum) {
        float[] melEnergies = new float[N_MELS];
        int nFreq = powerSpectrum.length;
        
        for (int melIdx = 0; melIdx < N_MELS; melIdx++) {
            float sum = 0;
            for (int freqIdx = 0; freqIdx < nFreq; freqIdx++) {
                sum += powerSpectrum[freqIdx] * melFilterbank[melIdx * nFreq + freqIdx];
            }
            melEnergies[melIdx] = sum;
        }
        
        return melEnergies;
    }
    
    private float[] createMelFilterbank() {
        int nFreq = N_FFT + 1;  // Match powerSpectrum length (n/2 + 1 where n = N_FFT * 2)
        float[] melFB = new float[N_MELS * nFreq];
        
        float melMin = hzToMel(0);
        float melMax = hzToMel(SAMPLE_RATE / 2);
        float melStep = (melMax - melMin) / (N_MELS + 1);
        
        float[] melCenters = new float[N_MELS + 2];
        for (int i = 0; i < N_MELS + 2; i++) {
            melCenters[i] = melMin + i * melStep;
        }
        
        float[] hzCenters = new float[N_MELS + 2];
        for (int i = 0; i < N_MELS + 2; i++) {
            hzCenters[i] = melToHz(melCenters[i]);
        }
        
        float[] fftFreqs = new float[nFreq];
        for (int i = 0; i < nFreq; i++) {
            fftFreqs[i] = i * SAMPLE_RATE / (float) N_FFT;
        }
        
        for (int melIdx = 0; melIdx < N_MELS; melIdx++) {
            float left = hzCenters[melIdx];
            float center = hzCenters[melIdx + 1];
            float right = hzCenters[melIdx + 2];
            
            for (int freqIdx = 0; freqIdx < nFreq; freqIdx++) {
                float freq = fftFreqs[freqIdx];
                if (freq >= left && freq <= center) {
                    melFB[melIdx * nFreq + freqIdx] = (freq - left) / (center - left);
                } else if (freq > center && freq <= right) {
                    melFB[melIdx * nFreq + freqIdx] = (right - freq) / (right - center);
                } else {
                    melFB[melIdx * nFreq + freqIdx] = 0;
                }
            }
        }
        
        return melFB;
    }
    
    private float[] createHannWindow() {
        float[] window = new float[N_FFT];
        for (int i = 0; i < WIN_LENGTH; i++) {
            window[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (WIN_LENGTH - 1)));
        }
        return window;
    }
    
    private float hzToMel(float hz) {
        return (float) (2595 * Math.log10(1 + hz / 700));
    }
    
    private float melToHz(float mel) {
        return (float) (700 * (Math.pow(10, mel / 2595) - 1));
    }
}
