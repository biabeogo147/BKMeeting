package com.navis.bkacs.asr.audio;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

public class ShortRingBufferTest {

    @Test
    public void appendAndClear_tracksSizeWithoutBoxingContract() throws Exception {
        Object buffer = newBuffer(4);

        append(buffer, new short[] {1, 2, 3});
        Assert.assertEquals(3, size(buffer));

        clear(buffer);
        Assert.assertEquals(0, size(buffer));
    }

    @Test
    public void drainTo_readsRequestedWindowAndLeavesRemainder() throws Exception {
        Object buffer = newBuffer(4);

        append(buffer, new short[] {10, 20, 30, 40, 50});
        short[] drained = new short[3];
        int copied = drainTo(buffer, drained, 0, drained.length);

        Assert.assertEquals(3, copied);
        Assert.assertArrayEquals(new short[] {10, 20, 30}, drained);
        Assert.assertEquals(2, size(buffer));

        short[] remainder = drainAll(buffer);
        Assert.assertArrayEquals(new short[] {40, 50}, remainder);
        Assert.assertEquals(0, size(buffer));
    }

    @Test
    public void wraparound_preservesOrderAcrossPartialDrains() throws Exception {
        Object buffer = newBuffer(4);

        append(buffer, new short[] {1, 2, 3, 4});
        short[] firstDrain = new short[3];
        Assert.assertEquals(3, drainTo(buffer, firstDrain, 0, firstDrain.length));
        Assert.assertArrayEquals(new short[] {1, 2, 3}, firstDrain);

        append(buffer, new short[] {5, 6, 7});
        Assert.assertEquals(4, size(buffer));

        short[] all = drainAll(buffer);
        Assert.assertArrayEquals(new short[] {4, 5, 6, 7}, all);
        Assert.assertEquals(0, size(buffer));
    }

    @Test
    public void toArray_returnsOrderedCopyWithoutDraining() throws Exception {
        Object buffer = newBuffer(4);

        append(buffer, new short[] {11, 12, 13, 14});
        short[] firstDrain = new short[2];
        Assert.assertEquals(2, drainTo(buffer, firstDrain, 0, firstDrain.length));
        append(buffer, new short[] {15, 16});

        short[] preview = toArray(buffer);
        Assert.assertArrayEquals(new short[] {13, 14, 15, 16}, preview);
        Assert.assertEquals(4, size(buffer));

        short[] drained = drainAll(buffer);
        Assert.assertArrayEquals(new short[] {13, 14, 15, 16}, drained);
    }

    private static Object newBuffer(int capacity) throws Exception {
        Class<?> type = Class.forName("com.navis.bkacs.asr.audio.ShortRingBuffer");
        Constructor<?> constructor = type.getDeclaredConstructor(int.class);
        constructor.setAccessible(true);
        return constructor.newInstance(capacity);
    }

    private static void append(Object buffer, short[] samples) throws Exception {
        Method method = buffer.getClass().getDeclaredMethod("append", short[].class);
        method.setAccessible(true);
        method.invoke(buffer, new Object[] {samples});
    }

    private static int size(Object buffer) throws Exception {
        Method method = buffer.getClass().getDeclaredMethod("size");
        method.setAccessible(true);
        return (Integer) method.invoke(buffer);
    }

    private static void clear(Object buffer) throws Exception {
        Method method = buffer.getClass().getDeclaredMethod("clear");
        method.setAccessible(true);
        method.invoke(buffer);
    }

    private static int drainTo(Object buffer, short[] destination, int offset, int length) throws Exception {
        Method method = buffer.getClass().getDeclaredMethod("drainTo", short[].class, int.class, int.class);
        method.setAccessible(true);
        return (Integer) method.invoke(buffer, destination, offset, length);
    }

    private static short[] drainAll(Object buffer) throws Exception {
        Method method = buffer.getClass().getDeclaredMethod("drainAll");
        method.setAccessible(true);
        return (short[]) method.invoke(buffer);
    }

    private static short[] toArray(Object buffer) throws Exception {
        Method method = buffer.getClass().getDeclaredMethod("toArray");
        method.setAccessible(true);
        return (short[]) method.invoke(buffer);
    }
}
