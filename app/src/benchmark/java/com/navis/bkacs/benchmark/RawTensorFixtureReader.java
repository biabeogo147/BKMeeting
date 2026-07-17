package com.navis.bkacs.benchmark;

import ai.onnxruntime.OnnxJavaType;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

public final class RawTensorFixtureReader {
    private RawTensorFixtureReader() {
    }

    public static TensorData read(File fixtureRoot, TensorRecord record) throws IOException {
        if (fixtureRoot == null || record == null) {
            throw new IllegalArgumentException("Fixture root and tensor record are required");
        }
        File root = fixtureRoot.getCanonicalFile();
        File source = new File(root, record.file).getCanonicalFile();
        if (!source.toPath().startsWith(root.toPath()) || !source.isFile()) {
            throw new IllegalArgumentException("Tensor path escapes the fixture root: " + record.file);
        }
        TypeContract contract = TypeContract.from(record.dtype);
        long elements = 1L;
        if (record.shape == null || record.shape.length == 0) {
            throw new IllegalArgumentException("Tensor shape must not be empty");
        }
        for (long dimension : record.shape) {
            if (dimension <= 0L) {
                throw new IllegalArgumentException("Tensor dimensions must be positive");
            }
            elements = Math.multiplyExact(elements, dimension);
        }
        long expectedBytes = Math.multiplyExact(elements, contract.bytesPerElement);
        byte[] bytes = Files.readAllBytes(source.toPath());
        if (bytes.length != expectedBytes) {
            throw new IllegalArgumentException(
                    "Tensor byte count does not match dtype and shape: expected "
                            + expectedBytes + ", observed " + bytes.length
            );
        }
        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put(bytes);
        buffer.flip();
        return new TensorData(buffer, record.shape.clone(), contract.onnxType);
    }

    public static final class TensorRecord {
        public final String file;
        public final String dtype;
        public final long[] shape;

        public TensorRecord(String file, String dtype, long[] shape) {
            this.file = file;
            this.dtype = dtype;
            this.shape = shape == null ? null : shape.clone();
        }
    }

    public static final class TensorData {
        public final ByteBuffer data;
        public final long[] shape;
        public final OnnxJavaType type;

        private TensorData(ByteBuffer data, long[] shape, OnnxJavaType type) {
            this.data = data;
            this.shape = shape;
            this.type = type;
        }
    }

    private enum TypeContract {
        FLOAT32("<f4", 4, OnnxJavaType.FLOAT),
        INT32("<i4", 4, OnnxJavaType.INT32),
        INT64("<i8", 8, OnnxJavaType.INT64),
        UINT8("|u1", 1, OnnxJavaType.UINT8),
        BOOLEAN("|b1", 1, OnnxJavaType.BOOL);

        private final String numpyDtype;
        private final int bytesPerElement;
        private final OnnxJavaType onnxType;

        TypeContract(String numpyDtype, int bytesPerElement, OnnxJavaType onnxType) {
            this.numpyDtype = numpyDtype;
            this.bytesPerElement = bytesPerElement;
            this.onnxType = onnxType;
        }

        private static TypeContract from(String value) {
            for (TypeContract contract : values()) {
                if (contract.numpyDtype.equals(value)) {
                    return contract;
                }
            }
            throw new IllegalArgumentException("Unsupported tensor dtype: " + value);
        }
    }
}
