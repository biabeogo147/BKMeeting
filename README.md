# BKMeeting

BKMeeting kết hợp [Model Engineering](model-engineering/README.md) và ứng dụng Android nhận dạng tiếng Việt. Zipformer tạo bản chép lời, VPCD khôi phục dấu câu. Python chuẩn bị và kiểm tra mô hình, Android dùng cùng kho artifact cho CPU và Qualcomm HTP.

## Làm việc trong một repo

- Chạy Python từ `model-engineering/`. Kiểm tra CLI bằng `PYTHONPATH=src python -m model_engineering --help`.
- Chạy Gradle và các lệnh trong `tools/` từ gốc BKMeeting, trừ khi hướng dẫn ghi thư mục khác.
- `modelassets/src/main/assets/model-repository/` chứa bốn artifact triển khai ngoài Git. CLI Python có thể đọc bộ FP32 tại đây khi thiếu nguồn cục bộ. Xem [cách kiểm tra dữ liệu](docs/getting-started.md).

## Start here

1. [Working agreement](AGENTS.md)
2. [Documentation index](docs/README.md)
3. [Getting started](docs/getting-started.md)
4. [Architecture](docs/architecture.md)
5. [Source-code guide](docs/android/source-code-guide.md)

Clean clone không tự có model binary. Trước khi build, materialize repository canonical từ `model-engineering` vào `modelassets/src/main/assets/model-repository/`.

## Runtime surfaces

- `cpuCompat`: hai artifact FP32 fixed-shape, toàn bộ model session chạy ONNX Runtime CPU.
- `qnnOfficialArm64`: Zipformer encoder và VPCD model chạy strict QNN HTP; decoder, joiner, tokenizer và autoregressive loop vẫn chạy CPU.
- `qnnOfficialArm64Benchmark`: APK mỏng, không chứa model; Appium ZIP lấy artifact và fixtures từ cùng model repository.

App chính không cho chọn model bằng display name. Build surface quyết định configuration thông qua `model-index.json` và manifest v2.

## Host verification

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:verifyModelRepository
./gradlew :app:assembleCpuCompatDebug
./gradlew :app:assembleQnnOfficialArm64Benchmark
./gradlew :app:bundleQnnOfficialArm64Debug
```

Build thành công chỉ chứng minh package contract. QNN HTP cần strict proof trên Snapdragon; xem [Qualcomm NPU operations](docs/android/qualcomm-npu-operations.md).

## Canonical documentation

- [Runtime configuration](docs/android/runtime-configuration.md)
- [Testing](docs/android/testing.md)
- [QDC Appium benchmark](docs/benchmarking/qdc-appium-benchmark.md)
- [Retained evidence](docs/evidence/README.md)
- [Model repository contract](modelassets/README.md)
