# BKMeeting

BKMeeting là Android runtime cho nhận dạng tiếng Việt bằng Zipformer và khôi phục dấu câu bằng VPCD. Repo sở hữu giao diện, streaming orchestration, ONNX Runtime provider wiring, model packaging và bằng chứng chạy trên thiết bị. `quantized-viet-asr-model` sở hữu model preparation, quantization và Qualcomm AI Hub compilation.

## Start here

1. [Working agreement](AGENTS.md)
2. [Documentation index](docs/README.md)
3. [Getting started](docs/getting-started.md)
4. [Architecture](docs/architecture.md)
5. [Source-code guide](docs/source-code-guide.md)

Clean clone không tự có model binary. Trước khi build, materialize repository canonical từ `quantized-viet-asr-model` vào `modelassets/src/main/assets/model-repository/`.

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

Build thành công chỉ chứng minh package contract. QNN HTP cần strict proof trên Snapdragon; xem [Qualcomm NPU operations](docs/qualcomm-npu-operations.md).

## Canonical documentation

- [Runtime configuration](docs/runtime-configuration.md)
- [Testing](docs/testing.md)
- [QDC Appium benchmark](docs/qdc-appium-benchmark.md)
- [Retained evidence](docs/evidence/README.md)
- [Model repository contract](modelassets/README.md)
