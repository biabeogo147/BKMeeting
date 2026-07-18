# QDC Appium Model Benchmark

Workflow này đo model-level CPU–NPU trên cùng một Qualcomm Device Cloud (QDC) handset. Nó không test production UI và không đại diện Android app end-to-end.

## So sánh

Mỗi model có ba configuration:

1. `fp32-fixed-shape-onnxruntime-cpu` — FP32 ONNX bằng ONNX Runtime CPU.
2. `aimet-int8-int16-encoder-matmul-onnxruntime-cpu` — AIMET QDQ bằng CPU.
3. `aimet-int8-int16-encoder-matmul-aihub-qnn-htp` — `EPContext` ONNX + `model.bin` bằng QNN HTP strict.

Payload/expected output được sinh ở `quantized-viet-asr-model`; APK, Appium orchestration và device evidence thuộc BKMeeting.

## APK tối giản

`BenchmarkActivity` chỉ hiển thị model/configuration, trạng thái, nút chạy/retry và latency summary. Activity đọc request JSON từ external files; không có microphone, catalog selector hay production screen.

APK `qnnOfficialArm64Benchmark`:

- application ID riêng;
- không đóng gói production `modelassets`;
- dùng cùng ONNX Runtime QNN 1.24.3 và QNN runtime 2.45;
- nhận model bytes/fixtures qua Appium payload.

## Request/result contract

Request khóa model, configuration, representation, provider, artifact directory, fixture manifest, run index, 10 warm-up và 100 measurement iterations. Mỗi launch chỉ chạy một configuration và một repetition.

Result ghi:

- artifact/fixture checksum;
- provider và placement proof;
- session creation time;
- 100 finite `OrtSession.run()` observations;
- Proportional Set Size (PSS) memory sau load và sau run;
- output validation;
- device identity và lỗi có cấu trúc.

Tensor load, validation và aggregation nằm ngoài timing. Measured session không bật QNN profiling; một validation session riêng có thể bật profiling để chứng minh placement.

Placement validation bật ONNX Runtime JSON profiling và QNN `basic` profiling. QNN provider nhận `profiling_file_path` trỏ tới một CSV tạm dưới `results/profiles/`; thiếu option này làm `EPContext` bị từ chối ngay khi tạo session trên ONNX Runtime QNN 1.24.3. Evidence công khai vẫn dùng checksum của ONNX Runtime JSON và chỉ đạt khi file đó có node event thuộc `QNNExecutionProvider`; QNN CSV là dữ liệu chẩn đoán backend, không nằm trong measured latency.

Các ONNX trong payload đã được prepare/quantize trước khi đóng gói. Benchmark đặt graph optimization của ONNX Runtime Android thành `NO_OPT` cho cả measured session và placement-validation session: không tối ưu lại graph trên thiết bị, giữ nguyên Quantize/Dequantize scope và tránh lỗi initializer của ONNX Runtime 1.24.3 khi xử lý lại control-flow graph Zipformer. Quy tắc này chỉ áp dụng cho benchmark source set; production runtime vẫn giữ policy riêng của ứng dụng.

Appium giữ nguyên 9 result JSON tại `/qdc/logs/<model>/raw/`. Sau khi toàn bộ result set qua schema/model/device/payload/quality/placement validation, ba NPU launch phải pull raw ONNX Runtime profile từ chính xác `results/profiles/<file>` trên device vào `/qdc/logs/<model>/raw/profiles/<file>`. Path tuyệt đối, path traversal, tên trùng, file thiếu hoặc SHA-256 không khớp `profiling_artifact_checksum` đều là job failure.

## Balanced schedule

```text
Round 1: FP32 CPU → QDQ CPU → EPContext NPU
Round 2: QDQ CPU → EPContext NPU → FP32 CPU
Round 3: EPContext NPU → FP32 CPU → QDQ CPU
```

Mỗi model có 9 fresh-process launches và 900 measured inferences. Zipformer và VPCD dùng hai Appium ZIP riêng; không trộn latency chéo model nếu QDC cấp hai physical handset khác nhau.

## Quality gate

- Zipformer: transcript parity `5/5` giữa ba configurations sau decoder/joiner chung.
- VPCD: teacher-forced first-five top-1 `25/25`. APK không tuyên bố full restored-output parity vì timing chỉ bao phủ một model invocation, không chạy autoregressive loop.
- NPU: `libQnnHtp.so`, CPU fallback bị tắt và ONNX Runtime profile phải ghi nhận QNN Execution Provider.
- Mỗi configuration: đủ 3 repetitions × 100 observations, cùng device và đúng checksum.

Comparison chỉ valid khi tất cả điều kiện đạt. System profiling của QDC là context bổ sung, không thay in-app latency.

## Metrics

Trên 300 observations mỗi configuration, report median, p95 nearest-rank, min, max, mean và population standard deviation; đồng thời report median session creation time và PSS memory.

Ba tỷ lệ cần tách rõ:

- FP32 CPU / QDQ CPU: lợi ích quantization trên CPU.
- QDQ CPU / EPContext NPU: lợi ích deployment NPU.
- FP32 CPU / EPContext NPU: app reference speedup ở model boundary.

Không đặt pass/fail performance threshold khi chưa có product budget. Regression phải được báo cáo trung thực.

## Build và checkpoint

```bash
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:assembleQnnOfficialArm64Benchmark
cd tools/qdc-appium
python -m pytest unit
```

Mỗi generated ZIP phải chứa `tests/test_model_benchmark.py` và sibling `qdc_benchmark/`. Entrypoint bootstrap extracted package root trước khi import sibling package, vì QDC có thể collect với chỉ `/qdc/appium/tests` trên `sys.path`. Unit package-isolation smoke extract một generated package và chạy `pytest --collect-only` trong isolated mode để ngăn repo root/PYTHONPATH che lỗi packaging. WebDriver kết nối tới QDC-managed Appium server qua base path chính thức `http://127.0.0.1:4723/wd/hub`; chỉ dùng `APPIUM_SERVER_URL` khi môi trường chạy cung cấp override rõ ràng.

Source và hai package structures phải được local-verify trước khi mở QDC. Lần chạy 2026-07-18 không mở Interactive Session: full Zipformer Automated Job đồng thời làm smoke và measurement; chỉ sau khi job này hợp lệ mới submit VPCD.

## Kết quả 2026-07-18

Cả hai comparison đều hợp lệ trên Snapdragon 8 Gen 2 HDK8550, Android 14/API 34. Mỗi configuration có 300 observations; NPU placement được chứng minh bằng `QNNExecutionProvider`, `libQnnHtp.so`, HTP v73 trên CDSP và strict CPU-fallback disable.

| Model boundary | FP32 CPU median | QDQ CPU median | NPU median | FP32 CPU / NPU | QDQ CPU / NPU |
|---|---:|---:|---:|---:|---:|
| Zipformer encoder | 545.577 ms | 669.529 ms | 431.728 ms | 1.264× | 1.551× |
| VPCD invocation | 2,482.567 ms | 2,591.874 ms | 625.446 ms | 3.969× | 4.144× |

QDQ CPU chậm hơn FP32 CPU 22.72% với Zipformer và 4.40% với VPCD; lợi ích của artifact quantized xuất hiện khi deployment sang HTP, không phải chỉ từ representation QDQ trên CPU. Zipformer đạt transcript parity `5/5`; VPCD đạt teacher-forced first-five top-1 `25/25`. VPCD job không chạy full autoregressive loop nên không tuyên bố restored-output parity trên device.

- Zipformer QDC job: [704393](https://qdc.qualcomm.com/reports/job/automated/704393).
- VPCD QDC job: [704409](https://qdc.qualcomm.com/reports/job/automated/704409).
- Canonical report: `<QUANTIZED_MODEL_ROOT>/docs/evidence/2026-07-17-qdc-appium-cpu-npu-performance.md`.

Hai jobs dùng hai physical device serial khác nhau dù cùng target class và fingerprint image; không so latency tuyệt đối chéo model như cùng một máy.

## Giới hạn

- Zipformer timing chỉ bao encoder, không gồm decoder/joiner.
- VPCD timing chỉ một model invocation, không gồm toàn autoregressive loop.
- Fixtures là fixed-shape model inputs, không phải 100 audio records.
- Đây chưa phải startup, thermal, battery hay user-flow benchmark của production app.

Operational history và closure evidence nằm tại [completed QDC benchmark plan](plans/completed/2026-07-17-qdc-appium-cpu-npu-benchmark.md).
