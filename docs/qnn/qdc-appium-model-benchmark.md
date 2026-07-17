# QDC Appium Model Benchmark

## Mục tiêu

Workflow này chỉ đo model invocation trên Android. Nó không mở microphone, không chạy UI chính và không đại diện cho realtime app end-to-end.

Mỗi model chạy ba configuration trên cùng phone trong một Qualcomm Device Cloud Automated Job:

| Configuration | Provider |
|---|---|
| `fp32-fixed-shape-onnxruntime-cpu` | ONNX Runtime CPU |
| `aimet-int8-int16-encoder-matmul-onnxruntime-cpu` | ONNX Runtime CPU |
| `aimet-int8-int16-encoder-matmul-aihub-qnn-htp` | strict QNN HTP |

`quantized-viet-asr-model` sở hữu FP32/QDQ/EPContext bytes, fixtures, checksums và final comparison. BKMeeting sở hữu APK, Android timing, Appium orchestration và device truth.

## APK tối giản

Build variant `qnnOfficialArm64Benchmark` dùng ONNX Runtime QNN 1.24.3 và QNN runtime 2.45. APK không chứa production `modelassets`; Appium đẩy payload vào:

```text
/sdcard/Android/data/com.navis.bkacs.benchmark/files/benchmark/
```

`BenchmarkActivity` chỉ có model/configuration, trạng thái, một nút run/retry và latency summary. Request JSON chọn đúng một configuration/run. Activity ghi raw result dưới `benchmark/results/`.

## Timing contract

- Fresh app process cho mỗi run.
- Ba run cho mỗi configuration theo Latin-square order.
- 10 warm-up và 100 measured inference mỗi run.
- `SystemClock.elapsedRealtimeNanos()` chỉ bao quanh `OrtSession.run()`.
- CPU giữ default 2 intra-op và 1 inter-op thread.
- NPU dùng current app default HTP mode, profiling off trong measured session và cấm CPU fallback.
- Session creation và proportional set size memory được ghi riêng.

Zipformer timing chỉ gồm encoder. Decoder/joiner chỉ thuộc quality validation ngoài timing. VPCD timing chỉ gồm một model invocation, không gồm tokenizer hoặc autoregressive loop.

## Build và local verification

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:assembleQnnOfficialArm64Benchmark

PYTHONPATH=tools/qdc-appium \
python -m unittest discover -s tools/qdc-appium/unit -v
```

Model-specific package được tạo sau khi payload upstream tồn tại:

```bash
PYTHONPATH=tools/qdc-appium \
python tools/qdc-appium/package_benchmark.py \
  --model zipformer \
  --payload-root <MODEL_PIPELINE_BUILD_ROOT>/zipformer \
  --output build/qdc-appium/zipformer-appium.zip
```

Lặp lại với `vpcd`. ZIP dùng ZIP64 và giữ model bytes trong `payload/`; không commit APK, ZIP, payload hoặc raw result.

## QDC execution

1. Upload `app-qnnOfficialArm64-benchmark.apk` làm Application.
2. Upload Zipformer Appium ZIP làm Appium Python test package và bật QDC profiling.
3. Download `/qdc/logs/zipformer/raw/` và kiểm tra đủ chín JSON.
4. Chỉ sau khi Zipformer hợp lệ mới submit VPCD package.
5. Đưa raw results về `quantized-viet-asr-model` để chạy `android-benchmark-report`.

Appium force-stop app giữa run, launch `BenchmarkActivity`, click nút duy nhất, chờ `COMPLETED/FAILED` và pull result. Monkey Test không phù hợp vì không kiểm soát provider, order, iteration count hoặc result schema.

`BenchmarkActivity` chỉ xác nhận runtime output hữu hạn. Đây là smoke contract, không phải quality contract của model. Bộ tổng hợp upstream sẽ từ chối công bố speedup cho tới khi Zipformer có transcript parity `5/5`, hoặc VPCD có first-five top-1 `25/25` và restored-output parity `5/5`.

## Validity và blocker

Không công bố speedup nếu thiếu một trong các điều kiện:

- ba run và 100 observations mỗi configuration;
- cùng device allocation trong comparison của model;
- artifact checksum khớp retained evidence;
- quality contract đạt;
- strict QNN HTP không CPU/GPU fallback;
- mọi latency hữu hạn.

Nếu VPCD package vượt upload limit, không tách CPU/NPU sang hai device. Ghi blocker trong active plan; Interactive Session chỉ dùng để chẩn đoán package/runtime.
