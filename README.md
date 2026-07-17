# BKMeeting

BKMeeting là Android runtime cho Vietnamese streaming Automatic Speech Recognition (ASR) bằng Zipformer và punctuation/capitalization bằng VPCD. Repo này sở hữu UI, streaming orchestration, ONNX Runtime provider wiring, model bundle packaging và Android-device evidence.

## Start here

1. [AGENTS.md](AGENTS.md) — working agreement.
2. [docs/README.md](docs/README.md) — learning path theo vai trò.
3. [Getting started](docs/getting-started.md) — local control và asset prerequisites.
4. [Architecture](docs/architecture.md) — toàn cảnh runtime và truth boundaries.
5. [Source-code guide](docs/source-code-guide.md) — call chain và trình tự debug.

Clean clone không tự có đầy đủ model binaries. Artifact export/quantization/compile đến từ sibling `quantized-viet-asr-model`; BKMeeting chỉ consume bundle có manifest/checksum hợp lệ. Hai precompiled production namespaces hiện vẫn chứa bytes cũ và không được dùng làm performance evidence cho clean-rebuild artifacts; xem [current artifact record](docs/evidence/2026-05-24-model-quantization-and-artifact-refresh.md).

## Runtime surfaces

- `cpuCompat`: local/emulator CPU-safe control.
- `qnnOfficialArm64`: official ONNX Runtime QNN lane cho physical Snapdragon.
- `qnnOfficialArm64Benchmark`: APK tối giản cho model-level Appium benchmark.

Current component boundary:

- Zipformer CPU: encoder/decoder/joiner FP32 CPU.
- Zipformer NPU: compiled encoder QNN HTP; decoder/joiner FP32 CPU.
- VPCD CPU: FP32 hoặc AIMET QDQ model CPU; tokenizer/loop CPU.
- VPCD NPU validation: compiled model QNN HTP; tokenizer/loop CPU.

## Build and verification

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:assembleCpuCompatDebug

./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:assembleQnnOfficialArm64Debug

./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:assembleQnnOfficialArm64Benchmark
```

Local QNN package success chưa chứng minh NPU execution. Strict HTP proof cần thiết bị Snapdragon; xem [Qualcomm NPU operations](docs/qualcomm-npu-operations.md).

## Release truth

Offline model payload nằm trong install-time `modelassets`. Maintained release deliverable là Android App Bundle (AAB) rồi split/APKS delivery:

```bash
./gradlew :app:bundleQnnOfficialArm64Release
```

Single release APK bị chặn có chủ đích vì sẽ tạo deliverable gây hiểu nhầm với payload hiện tại.

## Current UI contract

Default config là sample-first (`ui.liveControlsEnabled=false`). Realtime partial xuất hiện trong lúc sample còn chạy; raw final xuất sau ASR finalization; punctuated final được promote bất đồng bộ. Các behavior keys và defaults nằm trong [runtime configuration](docs/runtime-configuration.md).

## Documentation

- [Testing](docs/testing.md)
- [Qualcomm NPU operations](docs/qualcomm-npu-operations.md)
- [QDC Appium benchmark](docs/qdc-appium-benchmark.md)
- [Retained evidence](docs/evidence/README.md)
- [Model asset contract](modelassets/README.md)
