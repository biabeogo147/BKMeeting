# Testing

Chọn gate theo truth cần chứng minh; không dùng host build để thay claim của physical NPU test.

## Test matrix

| Gate | Chứng minh |
|---|---|
| JVM unit | config, manifest, resolver, provider và model logic |
| Repository validation | index, manifest, safe path, checksum và canonical IDs |
| APK/AAB inspection | đúng artifact subset theo surface |
| Emulator CPU | lifecycle, UI và CPU-safe flow |
| QDC Appium | model-level CPU/NPU timing, quality fixtures, HTP proof |
| Snapdragon main app | full decode, punctuation và user-visible outputs |

## Host baseline

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:verifyModelRepository
./gradlew :app:assembleCpuCompatDebug
./gradlew :app:assembleQnnOfficialArm64Benchmark
./gradlew :app:bundleQnnOfficialArm64Debug
cd tools/qdc-appium
python -m pytest unit
```

Package inspection phải chứng minh:

- CPU APK không có `EPContext` hoặc NPU `model.bin`.
- QNN AAB base không có model; install-time pack không có FP32 primary model.
- benchmark APK không có ONNX/model.bin.
- Appium ZIP có đúng hai artifact/checksum của một model.

## Physical acceptance

Strict NPU proof cần:

- `libQnnHtp.so` và CPU fallback disabled;
- expected compiled checksum;
- session creation thành công;
- QNN Execution Provider profiling;
- Zipformer transcript parity `5/5`;
- VPCD first-five top-1 `25/25`, restored output parity `5/5`, không collapse;
- main app exact raw/final golden cho 10 bundled samples.

`CanonicalModelRepositoryDeviceTest` kiểm tra retained checksum, component placement và strict session load. Benchmark fixtures kiểm tra model-level output; main app smoke kiểm tra full orchestration.

## Failure behavior

Missing index, manifest, role, file hoặc checksum làm build/resolution fail. QNN primary component failure chặn session. Không chấp nhận CPU fallback, punctuation bypass, output rỗng hoặc khác golden như một NPU pass.
