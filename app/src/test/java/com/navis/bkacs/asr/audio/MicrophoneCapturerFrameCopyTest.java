package com.navis.bkacs.asr.audio;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class MicrophoneCapturerFrameCopyTest {

    @Test
    public void prepareFrameBuffers_reusesFullChunkWithoutCopy() throws Exception {
        short[] captureBuffer = new short[] {1, 2, 3, 4};

        Object prepared = prepareFrameBuffers(captureBuffer, captureBuffer.length);

        Assert.assertSame(captureBuffer, readShortArrayField(prepared, "frameSamples"));
        short[] nextCaptureBuffer = readShortArrayField(prepared, "nextCaptureBuffer");
        Assert.assertNotSame(captureBuffer, nextCaptureBuffer);
        Assert.assertEquals(captureBuffer.length, nextCaptureBuffer.length);
    }

    @Test
    public void prepareFrameBuffers_trimsShortReadAndKeepsCaptureBuffer() throws Exception {
        short[] captureBuffer = new short[] {5, 6, 7, 8};

        Object prepared = prepareFrameBuffers(captureBuffer, 2);

        Assert.assertArrayEquals(new short[] {5, 6}, readShortArrayField(prepared, "frameSamples"));
        Assert.assertSame(captureBuffer, readShortArrayField(prepared, "nextCaptureBuffer"));
    }

    private static Object prepareFrameBuffers(short[] captureBuffer, int read) throws Exception {
        Method method = MicrophoneCapturer.class.getDeclaredMethod("prepareFrameBuffers", short[].class, int.class);
        method.setAccessible(true);
        return method.invoke(null, captureBuffer, read);
    }

    private static short[] readShortArrayField(Object target, String fieldName) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return (short[]) field.get(target);
    }
}
