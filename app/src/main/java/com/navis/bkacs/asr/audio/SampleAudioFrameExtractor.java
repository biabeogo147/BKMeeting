package com.navis.bkacs.asr.audio;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SampleAudioFrameExtractor {
    private SampleAudioFrameExtractor() {
    }

    public static SampleSequence extractSequenceFromAsset(
            Context context,
            String assetPath,
            int targetSampleRate,
            int chunkMs
    ) throws IOException {
        DecodedPcm decoded = decodeToMonoPcm16(context, assetPath);
        short[] mono = decoded.sampleRate == targetSampleRate
                ? decoded.samples
                : resampleLinear(decoded.samples, decoded.sampleRate, targetSampleRate);
        return buildSampleSequence(mono, targetSampleRate, chunkMs);
    }

    public static List<AudioFrame> extractFramesFromAsset(
            Context context,
            String assetPath,
            int targetSampleRate,
            int chunkMs
    ) throws IOException {
        SampleSequence sequence = extractSequenceFromAsset(context, assetPath, targetSampleRate, chunkMs);
        List<AudioFrame> frames = new ArrayList<>();
        long startMs = System.currentTimeMillis();
        for (SampleChunk chunk : sequence.chunks) {
            frames.add(new AudioFrame(
                    chunk.samples,
                    sequence.sampleRate,
                    sequence.channels,
                    startMs + chunk.sampleOffsetMs
            ));
        }
        return frames;
    }

    static SampleSequence buildSampleSequence(short[] monoSamples, int sampleRate, int chunkMs) {
        int safeSampleRate = Math.max(1, sampleRate);
        int frameSamples = Math.max(1, (safeSampleRate * Math.max(1, chunkMs)) / 1000);
        short[] samples = monoSamples == null ? new short[0] : monoSamples;
        List<SampleChunk> chunks = new ArrayList<>();
        for (int i = 0; i < samples.length; i += frameSamples) {
            int len = Math.min(frameSamples, samples.length - i);
            short[] chunk = new short[len];
            System.arraycopy(samples, i, chunk, 0, len);
            long offsetMs = ((long) i * 1000L) / safeSampleRate;
            chunks.add(new SampleChunk(chunk, offsetMs));
        }
        long durationMs = ((long) samples.length * 1000L) / safeSampleRate;
        return new SampleSequence(
                safeSampleRate,
                1,
                durationMs,
                Collections.unmodifiableList(chunks)
        );
    }

    private static DecodedPcm decodeToMonoPcm16(Context context, String assetPath) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        AssetFileDescriptor afd = context.getAssets().openFd(assetPath);
        extractor.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());

        int audioTrack = -1;
        MediaFormat format = null;
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat f = extractor.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                audioTrack = i;
                format = f;
                break;
            }
        }
        if (audioTrack < 0 || format == null) {
            extractor.release();
            throw new IOException("No audio track in " + assetPath);
        }

        extractor.selectTrack(audioTrack);
        String mime = format.getString(MediaFormat.KEY_MIME);
        if (mime == null) {
            extractor.release();
            throw new IOException("Missing mime for " + assetPath);
        }

        MediaCodec codec = MediaCodec.createDecoderByType(mime);
        codec.configure(format, null, null, 0);
        codec.start();

        ByteArrayOutputStream pcmOut = new ByteArrayOutputStream();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

        boolean inputDone = false;
        boolean outputDone = false;

        while (!outputDone) {
            if (!inputDone) {
                int inIndex = codec.dequeueInputBuffer(10_000);
                if (inIndex >= 0) {
                    ByteBuffer inputBuffer = codec.getInputBuffer(inIndex);
                    if (inputBuffer == null) {
                        throw new IOException("Input buffer is null");
                    }
                    int sampleSize = extractor.readSampleData(inputBuffer, 0);
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputDone = true;
                    } else {
                        long pts = extractor.getSampleTime();
                        codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0);
                        extractor.advance();
                    }
                }
            }

            int outIndex = codec.dequeueOutputBuffer(info, 10_000);
            if (outIndex >= 0) {
                ByteBuffer outputBuffer = codec.getOutputBuffer(outIndex);
                if (outputBuffer != null && info.size > 0) {
                    byte[] data = new byte[info.size];
                    outputBuffer.get(data);
                    pcmOut.write(data, 0, data.length);
                }
                codec.releaseOutputBuffer(outIndex, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    outputDone = true;
                }
            }
        }

        codec.stop();
        codec.release();
        extractor.release();
        afd.close();

        int sampleRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                : 16000;
        int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                : 1;

        short[] raw = bytesToShortsLittleEndian(pcmOut.toByteArray());
        short[] mono = toMono(raw, channels);
        return new DecodedPcm(mono, sampleRate);
    }

    private static short[] bytesToShortsLittleEndian(byte[] bytes) {
        ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        short[] out = new short[bytes.length / 2];
        bb.asShortBuffer().get(out);
        return out;
    }

    private static short[] toMono(short[] samples, int channels) {
        if (channels <= 1) {
            return samples;
        }
        int frameCount = samples.length / channels;
        short[] mono = new short[frameCount];
        for (int i = 0; i < frameCount; i++) {
            int sum = 0;
            for (int c = 0; c < channels; c++) {
                sum += samples[i * channels + c];
            }
            mono[i] = (short) (sum / channels);
        }
        return mono;
    }

    private static short[] resampleLinear(short[] input, int srcRate, int dstRate) {
        if (srcRate == dstRate || input.length == 0) {
            return input;
        }
        int outLength = (int) ((long) input.length * dstRate / srcRate);
        short[] out = new short[outLength];
        for (int i = 0; i < outLength; i++) {
            double srcPos = ((double) i * srcRate) / dstRate;
            int left = (int) Math.floor(srcPos);
            int right = Math.min(left + 1, input.length - 1);
            double frac = srcPos - left;
            out[i] = (short) ((1.0 - frac) * input[left] + frac * input[right]);
        }
        return out;
    }

    private static final class DecodedPcm {
        final short[] samples;
        final int sampleRate;

        DecodedPcm(short[] samples, int sampleRate) {
            this.samples = samples;
            this.sampleRate = sampleRate;
        }
    }

    public static final class SampleSequence {
        public final int sampleRate;
        public final int channels;
        public final long durationMs;
        public final List<SampleChunk> chunks;

        SampleSequence(int sampleRate, int channels, long durationMs, List<SampleChunk> chunks) {
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.durationMs = Math.max(0L, durationMs);
            this.chunks = chunks == null ? Collections.emptyList() : chunks;
        }
    }

    public static final class SampleChunk {
        public final short[] samples;
        public final long sampleOffsetMs;

        SampleChunk(short[] samples, long sampleOffsetMs) {
            this.samples = samples == null ? new short[0] : samples;
            this.sampleOffsetMs = Math.max(0L, sampleOffsetMs);
        }
    }
}
