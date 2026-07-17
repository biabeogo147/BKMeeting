# Getting Started

Tài liệu này đưa developer mới tới một control path có thể kiểm tra được, không cố thay thế kiến thức cơ bản về Git, Android Studio, Java hay Gradle.

## Bức tranh workspace

- `BKMeeting`: Android UI, streaming runtime, ONNX Runtime session, model bundle packaging và device truth.
- `quantized-viet-asr-model`: export, fixed-shape preparation, quantization, AI Hub compile và host-side artifact verification.
- `<QUANTIZED_MODEL_ROOT>`: checkout hoặc artifact root do team cung cấp; không hard-code vào config được track.

Clean clone không tự có đầy đủ model binaries. Source code và fixture contract được track; model payload, APK, benchmark ZIP, raw logs và Gradle outputs là generated/ignored data.

## Chọn lane theo mục tiêu

| Lane | Dùng khi | Không chứng minh được |
|---|---|---|
| `cpuCompat` | phát triển chung, unit test, emulator, UI và CPU control | Qualcomm HTP placement |
| `qnnOfficialArm64` | package/runtime validation trên thiết bị Snapdragon arm64 | tính đúng trên emulator |
| `qnnOfficialArm64Benchmark` | model-level CPU–NPU benchmark có payload tách rời | app end-to-end latency |

Không đưa QNN artifact vào emulator để “giả lập NPU”. Emulator chỉ là truth cho shared Android logic.

## Asset preflight

Trước khi build, kiểm tra ba lớp contract:

1. namespace bundle mà catalog đang trỏ tới tồn tại;
2. manifest liệt kê đủ component, dtype, shape và relative path;
3. checksum của từng component khớp bytes được stage.

Các bundle quan trọng nằm dưới `modelassets/src/main/assets/models/`. Mỗi bundle cần manifest và fixture tương ứng; compiled model có thể kèm `model.bin` và `io_contract.json`. Đọc [modelassets README](../modelassets/README.md) trước khi sync bằng tay.

## Walkthrough local ở mức ý tưởng

### CPU control

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:assembleCpuCompatDebug
```

Kết quả mong đợi: config/bundle/provider tests xanh và APK debug được tạo. Khi chạy smoke trên emulator, provider phải là CPU; realtime partial xuất hiện trước raw/final output.

### QNN package preflight

```bash
./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:assembleQnnOfficialArm64Debug
```

Kết quả mong đợi: ONNX Runtime QNN và Qualcomm runtime 2.45 được đóng gói đủ cho arm64. Đây mới là package proof; chỉ strict test trên Snapdragon mới là execution proof.

### Benchmark harness

```bash
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:assembleQnnOfficialArm64Benchmark
```

APK benchmark không chứa production model assets. Payload được sinh từ `quantized-viet-asr-model` và đưa vào QDC package sau build. Xem [QDC Appium benchmark](qdc-appium-benchmark.md).

## Khi asset đến từ upstream

Chỉ chấp nhận handoff khi artifact provenance nối được:

```text
source checksum → preparation/quantization record → AI Hub compile record
→ downloaded artifact checksum → Android bundle manifest → device evidence
```

Nếu local bundle và upstream record khác checksum hoặc I/O contract, dừng sync. Không ghép `EPContext` ONNX với `model.bin` từ hai compile output khác nhau.

## Lỗi thường gặp

- Thiếu model binary: lấy bundle đã materialize từ team hoặc chạy workflow upstream; không tạo file placeholder.
- Manifest/checksum mismatch: xác định lại source artifact, không sửa checksum để “cho qua”.
- CPU/GPU host không load được `EPContext`: bình thường; artifact này dành cho QNN HTP.
- QNN provider đăng ký được nhưng strict test fail: kiểm tra runtime package, backend, artifact target và device chipset.
- APK quá lớn hoặc release install fail: release offline dùng AAB và install-time asset pack; xem [Qualcomm NPU operations](qualcomm-npu-operations.md).
- Unit test xanh nhưng app flow sai: chạy instrumentation phù hợp; unit truth không thay thế device/UI truth.
