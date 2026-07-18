# Qualcomm NPU Operations

Tài liệu này sở hữu handoff từ compiled model tới Android QNN HTP. Quantization và AI Hub compile thuộc `quantized-viet-asr-model`; BKMeeting chỉ nhận artifact đã có provenance.

## Maintained runtime lanes

- `cpuCompat`: ONNX Runtime CPU, emulator/local control.
- `qnnOfficialArm64`: `onnxruntime-android-qnn:1.24.3` và `qnn-runtime:2.45.0`, physical Snapdragon deployment.
- `qnnOfficialArm64Benchmark`: APK mỏng cho cùng-device model benchmark.

QNN HTP provider tối thiểu dùng `libQnnHtp.so`; strict proof cấm CPU Execution Provider fallback. Runtime/package versions phải khớp compile contract, hiện là Qualcomm AI Runtime 2.45 cho retained artifacts.

## Handoff contract

Từ `<QUANTIZED_MODEL_ROOT>`, mỗi deployable bundle cần:

- manifest v2 hoặc Android artifact manifest có role, representation, precision, shape, provider target và checksum;
- `EPContext` ONNX;
- `model.bin` external context nếu manifest khai báo;
- CPU support components (Zipformer decoder/joiner hoặc tokenizer data) nếu runtime cần;
- `io_contract.json` khi compiled I/O dtype khác source, ví dụ int64 được truncate thành int32;
- golden/sample fixtures dùng xác minh output.

Không suy backend từ namespace. Không reuse target theo display label. Resolve provenance bằng checksum và compile record.

Current sync blocker: production `modelassets` chưa khớp clean-rebuild artifacts. Zipformer đang stage encoder FP32 cũ không quantize (`mmd24d33q`) thay vì `mqep43d7m`; VPCD đang stage từ `mnjd5v7xn` thay vì `mqpyjggoq`. Không chạy current-model benchmark hoặc promotion từ các thư mục này. Dùng payload được resolve từ `<QUANTIZED_MODEL_ROOT>/docs/evidence/retained-artifacts.json` cho tới khi production synchronization được cho phép rõ ràng.

## Package flow

```mermaid
flowchart LR
    U["quantized-viet-asr-model artifact"] --> V["checksum + I/O preflight"]
    V --> B["Android bundle namespace"]
    B --> A["modelassets install-time pack"]
    A --> R["qnnOfficialArm64 AAB"]
    R --> S["split/APKS delivery"]
    S --> D["Snapdragon strict test"]
```

Debug APK có thể mirror assets vào base APK để IDE/emulator thuận tiện. Release offline không dùng một monolithic APK: payload model nằm trong install-time `modelassets`, nên product truth là AAB → split/APKS delivery.

```bash
./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:bundleQnnOfficialArm64Release
```

`assembleQnnOfficialArm64Release` bị chặn có chủ đích để tránh tạo đường dẫn deliverable gây hiểu nhầm.

## Device validation order

1. Package preflight và APK/AAB build.
2. CPU-safe/shared tests.
3. Strict Zipformer component test.
4. Strict VPCD component test.
5. App-flow smoke với catalog/default thực tế.
6. Chỉ sau đó mới benchmark hoặc promote.

Ví dụ strict instrumentation:

```bash
adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

## Target provider boundaries

- Zipformer canonical compiled artifact: AIMET INT8/INT16 encoder MatMul chạy QNN HTP; decoder/joiner FP32 CPU; tokenizer CPU.
- VPCD compiled: model session QNN HTP; tokenizer và autoregressive control CPU.
- CPU control bundles: toàn bộ ONNX sessions dùng CPU.

Diagnostics phải mô tả theo component, không chỉ “app dùng NPU”. Mixed architecture này là chủ đích.

## QDC Automated Job evidence

Appium ZIP được extract tại `/qdc/appium`; `tests/test_model_benchmark.py` phải tự thêm extracted package root trước khi import sibling `qdc_benchmark`. Local package-isolation gate phải collect generated ZIP với chỉ extracted `tests/` trên import path; repo root hoặc developer `PYTHONPATH` không được tham gia.

Mỗi model job giữ 9 result JSON ở `/qdc/logs/<model>/raw/`. Chỉ sau khi result set đủ 9 và qua validation, Appium pull ba ONNX Runtime profile của NPU runs vào `/qdc/logs/<model>/raw/profiles/`. Chỉ chấp nhận device-relative path `results/profiles/<file>` và byte-level SHA-256 khớp result JSON; không promote NPU evidence nếu profile thiếu, path thoát khỏi directory này hoặc checksum sai.

Lần chạy hợp lệ ngày 2026-07-18 dùng Snapdragon 8 Gen 2 HDK8550, Android 14/API 34:

| Model boundary | QDC job | FP32 CPU / NPU | QDQ CPU / NPU | Quality gate |
|---|---|---:|---:|---|
| Zipformer encoder | [704393](https://qdc.qualcomm.com/reports/job/automated/704393) | 1.264× | 1.551× | transcript parity `5/5` |
| VPCD invocation | [704409](https://qdc.qualcomm.com/reports/job/automated/704409) | 3.969× | 4.144× | teacher-forced top-1 `25/25` |

Cả sáu NPU runs có `libQnnHtp.so`, CPU fallback bị tắt, ONNX Runtime profile thuộc `QNNExecutionProvider` và Android log mở `libQnnHtpV73Skel.so` trên CDSP. Báo cáo đầy đủ nằm tại `<QUANTIZED_MODEL_ROOT>/docs/evidence/2026-07-17-qdc-appium-cpu-npu-performance.md`. Evidence này xác nhận model-level runtime; nó không gỡ production-sync blocker và không thay strict app smoke.

## Troubleshooting theo thứ tự

1. Checksum/manifest mismatch: quay lại artifact source; không sửa Android code.
2. I/O dtype/shape mismatch: kiểm tra `io_contract.json` và fixed-shape compile options.
3. Missing native library: chạy package verification, kiểm tra arm64 ABI và Maven runtime inputs.
4. Session creation fail: đối chiếu QAIRT version, chipset target, `EPContext`/`model.bin` pair.
5. CPU fallback: dùng strict mode và QNN profiling validation session; measured session không bật profiling nếu cần latency sạch.
6. QDC collection import fail: extract lại Appium ZIP và chạy package-isolation collection; kiểm tra `tests/` và sibling `qdc_benchmark/` cùng package root.
7. Output drift/collapse: dừng promotion, so quality fixture với pre-compile artifact.
8. Release install fail do kích thước: dùng bundletool/split delivery; không ép single APK mà không đổi packaging architecture.

## Promotion rule

Promote chỉ khi local provenance, package proof, exact canonical checksum, strict HTP placement, quality gate và app smoke đều đạt. AI Hub compile success không tự động trở thành Android deployment success. Xem [bản ghi artifact hiện tại](evidence/2026-05-24-model-quantization-and-artifact-refresh.md) và [QNN runtime validation](evidence/2026-06-22-qnn-runtime-validation.md).
