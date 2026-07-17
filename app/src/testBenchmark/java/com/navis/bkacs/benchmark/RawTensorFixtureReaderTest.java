package com.navis.bkacs.benchmark;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import ai.onnxruntime.OnnxJavaType;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class RawTensorFixtureReaderTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void readsLittleEndianFloatAndInt32Tensors() throws Exception {
        File fixtureRoot = temporaryFolder.newFolder("fixture");
        File floats = new File(fixtureRoot, "x.bin");
        File integers = new File(fixtureRoot, "x_lens.bin");
        write(floats, ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(1.5f).putFloat(2.5f));
        write(integers, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(2));

        RawTensorFixtureReader.TensorData floatTensor = RawTensorFixtureReader.read(
                fixtureRoot,
                new RawTensorFixtureReader.TensorRecord("x.bin", "<f4", new long[]{1, 2})
        );
        RawTensorFixtureReader.TensorData intTensor = RawTensorFixtureReader.read(
                fixtureRoot,
                new RawTensorFixtureReader.TensorRecord("x_lens.bin", "<i4", new long[]{1})
        );

        assertEquals(OnnxJavaType.FLOAT, floatTensor.type);
        assertEquals(OnnxJavaType.INT32, intTensor.type);
        assertArrayEquals(new long[]{1, 2}, floatTensor.shape);
        assertEquals(1.5f, floatTensor.data.order(ByteOrder.LITTLE_ENDIAN).getFloat(0), 0.000001f);
        assertEquals(2, intTensor.data.order(ByteOrder.LITTLE_ENDIAN).getInt(0));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsByteCountThatDoesNotMatchShape() throws Exception {
        File fixtureRoot = temporaryFolder.newFolder("invalid");
        File tensor = new File(fixtureRoot, "x.bin");
        write(tensor, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(1.0f));

        RawTensorFixtureReader.read(
                fixtureRoot,
                new RawTensorFixtureReader.TensorRecord("x.bin", "<f4", new long[]{1, 2})
        );
    }

    private static void write(File file, ByteBuffer buffer) throws Exception {
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(buffer.array());
        }
    }
}
