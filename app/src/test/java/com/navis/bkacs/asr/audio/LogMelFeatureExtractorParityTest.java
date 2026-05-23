package com.navis.bkacs.asr.audio;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;

public class LogMelFeatureExtractorParityTest {
    private static final float TOLERANCE = 1.0e-5f;

    @Test
    public void extract_matchesReferenceImplementationWithinTolerance() {
        LogMelFeatureExtractor extractor = new LogMelFeatureExtractor();
        short[] samples = sineWaveSamples(4_800, 523.25);

        float[][] actual = extractor.extract(samples);
        float[][] expected = new ReferenceExtractor().extract(samples, 0, samples.length);

        assertFeatureMatrixClose(expected, actual, TOLERANCE);
    }

    @Test
    public void reset_keepsStreamingParityWithReferenceImplementation() {
        LogMelFeatureExtractor actualExtractor = new LogMelFeatureExtractor();
        ReferenceExtractor expectedExtractor = new ReferenceExtractor();

        short[] firstChunk = sineWaveSamples(2_560, 440.0);
        short[] secondChunk = sineWaveSamples(1_280, 660.0);

        assertFeatureMatrixClose(
                expectedExtractor.extract(firstChunk, 0, firstChunk.length),
                actualExtractor.extract(firstChunk),
                TOLERANCE
        );

        actualExtractor.reset();
        expectedExtractor.reset();

        assertFeatureMatrixClose(
                expectedExtractor.extract(secondChunk, 0, secondChunk.length),
                actualExtractor.extract(secondChunk),
                TOLERANCE
        );
    }

    @Test
    public void extract_reusesScratchBuffersAcrossCalls() throws Exception {
        LogMelFeatureExtractor extractor = new LogMelFeatureExtractor();
        short[] firstChunk = sineWaveSamples(3_200, 440.0);
        short[] secondChunk = sineWaveSamples(1_600, 880.0);

        extractor.extract(firstChunk);
        Object normalizedScratchBefore = getField(extractor, "normalizedSamplesScratch");
        Object powerSpectrumBefore = getField(extractor, "powerSpectrumScratch");
        Object melScratchBefore = getField(extractor, "melEnergiesScratch");

        extractor.extract(secondChunk);

        Assert.assertSame(normalizedScratchBefore, getField(extractor, "normalizedSamplesScratch"));
        Assert.assertSame(powerSpectrumBefore, getField(extractor, "powerSpectrumScratch"));
        Assert.assertSame(melScratchBefore, getField(extractor, "melEnergiesScratch"));
    }

    private static Object getField(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static short[] sineWaveSamples(int length, double frequencyHz) {
        short[] samples = new short[length];
        for (int index = 0; index < length; index++) {
            samples[index] = (short) (Math.sin(2 * Math.PI * frequencyHz * index / 16_000.0) * 1200.0);
        }
        return samples;
    }

    private static void assertFeatureMatrixClose(float[][] expected, float[][] actual, float tolerance) {
        Assert.assertEquals("frame count mismatch", expected.length, actual.length);
        for (int frame = 0; frame < expected.length; frame++) {
            Assert.assertEquals("mel bins mismatch at frame " + frame, expected[frame].length, actual[frame].length);
            for (int bin = 0; bin < expected[frame].length; bin++) {
                Assert.assertEquals(
                        "mismatch at frame=" + frame + " bin=" + bin,
                        expected[frame][bin],
                        actual[frame][bin],
                        tolerance
                );
            }
        }
    }

    private static final class ReferenceExtractor {
        private static final int SAMPLE_RATE = 16000;
        private static final int N_FFT = 400;
        private static final int HOP_LENGTH = 160;
        private static final int WIN_LENGTH = 400;
        private static final int N_MELS = 80;
        private static final float F_MIN = 20.0f;
        private static final float F_MAX = 8000.0f;
        private static final float EPSILON = 1.0e-10f;

        private final be.tarsos.dsp.util.fft.FFT fft = new be.tarsos.dsp.util.fft.FFT(N_FFT);
        private final float[] hannWindow = createHannWindow();
        private final float[] melFilterbank = createMelFilterbank();
        private final float[] fftBuffer = new float[N_FFT];
        private final float[] fftAmplitudes = new float[N_FFT / 2];
        private final float[] prevSamples = new float[WIN_LENGTH];
        private int prevSampleCount;

        float[][] extract(short[] samples, int offset, int length) {
            float[] floatSamples = new float[length];
            for (int index = 0; index < length; index++) {
                floatSamples[index] = samples[offset + index] / 32768.0f;
            }

            int numFrames = 1 + (length + prevSampleCount - WIN_LENGTH) / HOP_LENGTH;
            if (numFrames <= 0) {
                cacheRemaining(floatSamples, length);
                return new float[0][N_MELS];
            }

            float[][] features = new float[numFrames][N_MELS];
            int nFreq = N_FFT / 2 + 1;

            for (int frame = 0; frame < numFrames; frame++) {
                int start = frame * HOP_LENGTH - prevSampleCount;
                for (int sampleIndex = 0; sampleIndex < WIN_LENGTH; sampleIndex++) {
                    int absoluteIndex = start + sampleIndex;
                    if (absoluteIndex < 0 && -absoluteIndex <= prevSampleCount) {
                        fftBuffer[sampleIndex] = prevSamples[prevSampleCount + absoluteIndex] * hannWindow[sampleIndex];
                    } else if (absoluteIndex >= 0 && absoluteIndex < length) {
                        fftBuffer[sampleIndex] = floatSamples[absoluteIndex] * hannWindow[sampleIndex];
                    } else {
                        fftBuffer[sampleIndex] = 0.0f;
                    }
                }

                fft.forwardTransform(fftBuffer);
                fft.modulus(fftBuffer, fftAmplitudes);

                float[] powerSpectrum = new float[nFreq];
                powerSpectrum[0] = fftAmplitudes[0] * fftAmplitudes[0];
                for (int freq = 1; freq < nFreq - 1; freq++) {
                    powerSpectrum[freq] = fftAmplitudes[freq] * fftAmplitudes[freq];
                }
                powerSpectrum[nFreq - 1] = (nFreq - 1 < fftAmplitudes.length)
                        ? fftAmplitudes[nFreq - 1] * fftAmplitudes[nFreq - 1]
                        : 0.0f;

                float[] melEnergies = applyMelFilterbank(powerSpectrum);
                for (int mel = 0; mel < N_MELS; mel++) {
                    features[frame][mel] = (float) Math.log(Math.max(EPSILON, melEnergies[mel]));
                }
            }

            int processedSamples = (numFrames - 1) * HOP_LENGTH + WIN_LENGTH - prevSampleCount;
            int remaining = length - processedSamples;
            if (remaining > 0) {
                cacheRemaining(floatSamples, processedSamples, remaining);
            }

            return features;
        }

        void reset() {
            prevSampleCount = 0;
        }

        private void cacheRemaining(float[] samples, int length) {
            cacheRemaining(samples, 0, length);
        }

        private void cacheRemaining(float[] samples, int offset, int length) {
            int safeLength = length;
            int safeOffset = offset;
            if (safeLength > WIN_LENGTH) {
                safeLength = WIN_LENGTH;
                safeOffset = samples.length - WIN_LENGTH;
            }
            System.arraycopy(samples, safeOffset, prevSamples, 0, safeLength);
            prevSampleCount = safeLength;
        }

        private float[] applyMelFilterbank(float[] powerSpectrum) {
            int nFreq = powerSpectrum.length;
            float[] melEnergies = new float[N_MELS];
            for (int melIdx = 0; melIdx < N_MELS; melIdx++) {
                float sum = 0.0f;
                int base = melIdx * nFreq;
                for (int freqIdx = 0; freqIdx < nFreq; freqIdx++) {
                    sum += powerSpectrum[freqIdx] * melFilterbank[base + freqIdx];
                }
                melEnergies[melIdx] = sum;
            }
            return melEnergies;
        }

        private float[] createMelFilterbank() {
            int nFreq = N_FFT / 2 + 1;
            float[] melFB = new float[N_MELS * nFreq];

            float melMin = hzToMel(F_MIN);
            float melMax = hzToMel(F_MAX);
            float melStep = (melMax - melMin) / (N_MELS + 1);

            float[] hzCenters = new float[N_MELS + 2];
            for (int index = 0; index < hzCenters.length; index++) {
                float mel = melMin + index * melStep;
                hzCenters[index] = melToHz(mel);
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
            for (int index = 0; index < WIN_LENGTH; index++) {
                window[index] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * index / (WIN_LENGTH - 1)));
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
}
