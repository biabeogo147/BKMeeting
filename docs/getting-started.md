# Getting Started

Mục tiêu local là kiểm chứng runtime và package contract; không cố giả lập Qualcomm HTP trên host.

## Workspace boundary

- `BKMeeting`: Android UI/runtime, repository filtering, package và device truth.
- `model-engineering`: model preparation, quantization, AI Hub compilation và repository materialization.
- `<MODEL_ENGINEERING_ROOT>` và `<BKMEETING_ROOT>`: portable placeholders; không ghi path máy vào tracked files.

Model binary, APK, Appium ZIP, raw result và Gradle output là generated/ignored data.

## Prepare model repository

Nếu bốn artifact đã có, từ gốc BKMeeting chạy kiểm tra chỉ đọc rồi bỏ qua bước xuất.

```bash
python tools/model_repository_assets.py verify --repository modelassets/src/main/assets/model-repository
(cd model-engineering && PYTHONPATH=src python -m model_engineering --help)
```

Xem [chuẩn bị dữ liệu](model-engineering/getting-started.md). Chỉ khi đã có [payload đầy đủ](model-engineering/aihub-android-operations.md#materialize-canonical-repository) và cần tạo lại kho, chạy lệnh sau từ `model-engineering/` với package đã cài hoặc `PYTHONPATH=src`.

```bash
python -m model_engineering android-model-repository \
  --build-root build/android-integration \
  --destination ../modelassets/src/main/assets/model-repository
```

Trở về gốc BKMeeting và xác minh index/manifests/checksums:

```bash
./gradlew :app:verifyModelRepository
```

Không copy ONNX thủ công. `EPContext` và `model.bin` phải đến từ cùng compile output; fixtures phải giữ checksum từ upstream.

## CPU development

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:assembleCpuCompatDebug
```

CPU APK chỉ chứa hai primary FP32 models. Emulator chứng minh UI/lifecycle/CPU logic, không chứng minh NPU.

## QNN package preflight

```bash
./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:bundleQnnOfficialArm64Debug
```

QNN AAB đặt repository đã filter trong install-time asset pack. Base module không chứa model. Package success chưa chứng minh HTP execution.

## Benchmark harness

```bash
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:assembleQnnOfficialArm64Benchmark
cd tools/qdc-appium
python -m pytest unit
```

Benchmark APK không chứa model. Hai Appium ZIP lấy FP32, NPU và fixtures từ cùng repository; xem [QDC Appium benchmark](benchmarking/qdc-appium-benchmark.md).

## Common failures

- Thiếu repository: materialize từ upstream; không tạo placeholder bytes.
- Checksum mismatch: dừng tại provenance boundary, không sửa checksum cho qua.
- Host không load `EPContext`: bình thường; representation này dành cho QNN HTP.
- QNN session fail: kiểm tra device/HTP, runtime 2.45, artifact target và external data.
- Release quá lớn: dùng AAB + install-time asset pack, không ép single APK.
