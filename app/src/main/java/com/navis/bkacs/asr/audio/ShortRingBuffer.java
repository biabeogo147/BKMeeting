package com.navis.bkacs.asr.audio;

import java.util.Arrays;

public final class ShortRingBuffer {
    private short[] values;
    private int head;
    private int size;

    public ShortRingBuffer(int initialCapacity) {
        this.values = new short[Math.max(1, initialCapacity)];
        this.head = 0;
        this.size = 0;
    }

    public void append(short[] samples) {
        if (samples == null || samples.length == 0) {
            return;
        }
        append(samples, 0, samples.length);
    }

    public void append(short[] samples, int offset, int length) {
        if (samples == null || length <= 0) {
            return;
        }
        int safeOffset = Math.max(0, offset);
        int safeLength = Math.max(0, Math.min(length, samples.length - safeOffset));
        if (safeLength == 0) {
            return;
        }

        ensureCapacity(size + safeLength);
        int tail = (head + size) % values.length;
        int firstCopy = Math.min(safeLength, values.length - tail);
        System.arraycopy(samples, safeOffset, values, tail, firstCopy);
        if (safeLength > firstCopy) {
            System.arraycopy(samples, safeOffset + firstCopy, values, 0, safeLength - firstCopy);
        }
        size += safeLength;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size <= 0;
    }

    public void clear() {
        head = 0;
        size = 0;
    }

    public int drainTo(short[] destination, int offset, int length) {
        if (destination == null || length <= 0 || size <= 0) {
            return 0;
        }
        int safeOffset = Math.max(0, offset);
        if (safeOffset >= destination.length) {
            return 0;
        }
        int requested = Math.min(length, destination.length - safeOffset);
        int drainCount = Math.min(size, Math.max(0, requested));
        if (drainCount == 0) {
            return 0;
        }

        int firstCopy = Math.min(drainCount, values.length - head);
        System.arraycopy(values, head, destination, safeOffset, firstCopy);
        if (drainCount > firstCopy) {
            System.arraycopy(values, 0, destination, safeOffset + firstCopy, drainCount - firstCopy);
        }
        head = (head + drainCount) % values.length;
        size -= drainCount;
        if (size == 0) {
            head = 0;
        }
        return drainCount;
    }

    public short[] drainAll() {
        short[] drained = new short[size];
        drainTo(drained, 0, drained.length);
        return drained;
    }

    public short[] toArray() {
        short[] copy = new short[size];
        copyTo(copy, 0, copy.length);
        return copy;
    }

    public int copyTo(short[] destination, int offset, int length) {
        if (destination == null || length <= 0 || size <= 0) {
            return 0;
        }
        int safeOffset = Math.max(0, offset);
        if (safeOffset >= destination.length) {
            return 0;
        }
        int requested = Math.min(length, destination.length - safeOffset);
        int copyCount = Math.min(size, Math.max(0, requested));
        if (copyCount == 0) {
            return 0;
        }

        int firstCopy = Math.min(copyCount, values.length - head);
        System.arraycopy(values, head, destination, safeOffset, firstCopy);
        if (copyCount > firstCopy) {
            System.arraycopy(values, 0, destination, safeOffset + firstCopy, copyCount - firstCopy);
        }
        return copyCount;
    }

    private void ensureCapacity(int requiredCapacity) {
        if (requiredCapacity <= values.length) {
            return;
        }
        int newCapacity = Math.max(requiredCapacity, values.length * 2);
        short[] expanded = Arrays.copyOf(values, newCapacity);
        if (size > 0 && head != 0) {
            expanded = new short[newCapacity];
            int firstCopy = Math.min(size, values.length - head);
            System.arraycopy(values, head, expanded, 0, firstCopy);
            if (size > firstCopy) {
                System.arraycopy(values, 0, expanded, firstCopy, size - firstCopy);
            }
        }
        values = expanded;
        head = 0;
    }
}
