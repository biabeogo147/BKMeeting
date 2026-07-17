package com.navis.bkacs.benchmark;

import android.content.Context;
import android.os.SystemClock;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxJavaType;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

import com.navis.bkacs.asr.api.AsrConfig;
import com.navis.bkacs.runtime.ExecutionMode;
import com.navis.bkacs.runtime.OrtSessionOptionsFactory;
import com.navis.bkacs.runtime.QnnRuntimeBootstrap;
import com.navis.bkacs.runtime.RuntimeConfig;
import com.navis.bkacs.runtime.RuntimeProvider;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OrtModelBenchmarkSession implements BenchmarkEngine.Session, AutoCloseable {
    private final OrtEnvironment environment;
    private final OrtSession session;
    private final File payloadRoot;
    private final BenchmarkManifest manifest;
    private final String payloadManifestChecksum;
    private final double sessionCreationMs;
    private final List<OnnxTensor> preparedTensors = new ArrayList<>();
    private final Map<String, OnnxTensor> preparedInputs = new LinkedHashMap<>();
    private OrtSession.Result pendingResult;
    private int fixtureCursor;
    private boolean runtimeOutputValid = true;

    public OrtModelBenchmarkSession(
            Context context,
            File payloadRoot,
            BenchmarkRequest request
    ) throws Exception {
        this.payloadRoot = payloadRoot.getCanonicalFile();
        File manifestFile = resolveInsidePayload(request.fixtureManifest);
        this.payloadManifestChecksum = PayloadDigest.sha256(manifestFile);
        this.manifest = BenchmarkManifest.fromFile(manifestFile);
        this.manifest.verifyFiles(this.payloadRoot);
        if (!request.model.equals(manifest.model)) {
            throw new IllegalArgumentException("Request model does not match benchmark manifest");
        }
        QnnRuntimeBootstrap.registerContext(context);
        RuntimeConfig defaults = new RuntimeConfig();
        boolean usesNpu = "qnn-htp".equals(request.provider);
        RuntimeConfig runtime = usesNpu
                ? new RuntimeConfig(
                        ExecutionMode.QNN_HTP_STRICT,
                        defaults.qnnBackendType,
                        defaults.htpPerformanceMode,
                        false
                )
                : defaults;
        QnnRuntimeBootstrap.prepare(runtime);
        this.environment = OrtEnvironment.getEnvironment();
        RuntimeProvider provider = usesNpu ? RuntimeProvider.QNN_HTP : RuntimeProvider.CPU;
        OrtSession.SessionOptions options = new OrtSessionOptionsFactory().createRaw(
                provider,
                usesNpu,
                runtime,
                new AsrConfig.InferenceConfig()
        );
        File modelPath = resolveInsidePayload(request.artifactDirectory + "/model.onnx");
        long sessionStarted = SystemClock.elapsedRealtimeNanos();
        this.session = environment.createSession(modelPath.getAbsolutePath(), options);
        this.sessionCreationMs = (
                SystemClock.elapsedRealtimeNanos() - sessionStarted
        ) / 1_000_000.0;
    }

    @Override
    public void prepare() throws Exception {
        closePreparedTensors();
        BenchmarkManifest.Fixture fixture = manifest.fixtures.get(fixtureCursor % manifest.fixtures.size());
        fixtureCursor += 1;
        for (Map.Entry<String, BenchmarkManifest.Tensor> entry : fixture.inputs.entrySet()) {
            String name = entry.getKey();
            BenchmarkManifest.Tensor tensor = entry.getValue();
            RawTensorFixtureReader.TensorData data = RawTensorFixtureReader.read(
                    payloadRoot,
                    new RawTensorFixtureReader.TensorRecord(tensor.file, tensor.dtype, tensor.shape)
            );
            NodeInfo nodeInfo = session.getInputInfo().get(name);
            if (nodeInfo == null || !(nodeInfo.getInfo() instanceof TensorInfo)) {
                throw new IllegalArgumentException("Fixture input is not present in model I/O: " + name);
            }
            OnnxJavaType expectedType = ((TensorInfo) nodeInfo.getInfo()).type;
            ByteBuffer converted = convert(data, expectedType);
            OnnxTensor input = OnnxTensor.createTensor(
                    environment,
                    converted,
                    data.shape,
                    expectedType
            );
            preparedInputs.put(name, input);
            preparedTensors.add(input);
        }
    }

    @Override
    public void run() throws Exception {
        if (pendingResult != null) {
            throw new IllegalStateException("Previous inference result was not finalized");
        }
        pendingResult = session.run(preparedInputs);
    }

    @Override
    public void finish() throws Exception {
        if (pendingResult == null) {
            throw new IllegalStateException("No pending inference result exists");
        }
        try {
            for (Map.Entry<String, OnnxValue> output : pendingResult) {
                runtimeOutputValid &= isFiniteTensor(output.getValue());
            }
        } finally {
            pendingResult.close();
            pendingResult = null;
        }
    }

    public boolean isRuntimeOutputValid() {
        return runtimeOutputValid;
    }

    public String artifactId() {
        return manifest.artifactId;
    }

    public String payloadManifestChecksum() {
        return payloadManifestChecksum;
    }

    public double sessionCreationMs() {
        return sessionCreationMs;
    }

    @Override
    public void close() {
        if (pendingResult != null) {
            pendingResult.close();
            pendingResult = null;
        }
        closePreparedTensors();
        try {
            session.close();
        } catch (Exception ignored) {
        }
        try {
            environment.close();
        } catch (Exception ignored) {
        }
    }

    private File resolveInsidePayload(String relative) throws Exception {
        File resolved = new File(payloadRoot, relative).getCanonicalFile();
        if (!resolved.toPath().startsWith(payloadRoot.toPath()) || !resolved.isFile()) {
            throw new IllegalArgumentException("Payload path is missing or escapes its root: " + relative);
        }
        return resolved;
    }

    private void closePreparedTensors() {
        for (OnnxTensor tensor : preparedTensors) {
            tensor.close();
        }
        preparedTensors.clear();
        preparedInputs.clear();
    }

    private static ByteBuffer convert(
            RawTensorFixtureReader.TensorData data,
            OnnxJavaType expectedType
    ) {
        ByteBuffer source = data.data.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        source.rewind();
        if (data.type == expectedType) {
            return source;
        }
        int elements = 1;
        for (long dimension : data.shape) {
            elements = Math.multiplyExact(elements, Math.toIntExact(dimension));
        }
        if (data.type == OnnxJavaType.INT32 && expectedType == OnnxJavaType.INT64) {
            ByteBuffer converted = ByteBuffer.allocateDirect(elements * Long.BYTES).order(ByteOrder.LITTLE_ENDIAN);
            for (int index = 0; index < elements; index++) {
                converted.putLong(source.getInt());
            }
            converted.flip();
            return converted;
        }
        if (data.type == OnnxJavaType.INT64 && expectedType == OnnxJavaType.INT32) {
            ByteBuffer converted = ByteBuffer.allocateDirect(elements * Integer.BYTES).order(ByteOrder.LITTLE_ENDIAN);
            for (int index = 0; index < elements; index++) {
                converted.putInt(Math.toIntExact(source.getLong()));
            }
            converted.flip();
            return converted;
        }
        throw new IllegalArgumentException(
                "Fixture dtype " + data.type + " cannot satisfy model input dtype " + expectedType
        );
    }

    private static boolean isFiniteTensor(OnnxValue value) throws Exception {
        if (!(value instanceof OnnxTensor)) {
            return value != null;
        }
        OnnxTensor tensor = (OnnxTensor) value;
        TensorInfo info = tensor.getInfo();
        if (info.type == OnnxJavaType.FLOAT) {
            java.nio.FloatBuffer values = tensor.getFloatBuffer();
            while (values.hasRemaining()) {
                if (!Float.isFinite(values.get())) {
                    return false;
                }
            }
        } else if (info.type == OnnxJavaType.DOUBLE) {
            java.nio.DoubleBuffer values = tensor.getDoubleBuffer();
            while (values.hasRemaining()) {
                if (!Double.isFinite(values.get())) {
                    return false;
                }
            }
        }
        return true;
    }
}
