# Qualcomm NPU Operations

Tài liệu này bắt đầu tại Android handoff. Quantization và compile thuộc `quantized-viet-asr-model`.

## Materialize repository

```bash
python -m model_pipeline android-model-repository \
  --build-root build/android-integration \
  --destination <BKMEETING_ROOT>/modelassets/src/main/assets/model-repository
```

Lệnh stage toàn bộ output rồi promote nguyên tử. Mismatch retained checksum, unsafe path hoặc thiếu component phải dừng.

## Package surfaces

Ba package surface phục vụ ba mục đích khác nhau; không dùng lẫn artifact giữa
chúng:

| Mục đích | Build output | Model bytes | Cách dùng trên QDC |
|---|---|---|---|
| CPU control của app chính | `app-cpuCompat-debug.apk` | FP32 trong APK | cài trực tiếp trong Interactive Session |
| Automated model benchmark | `app-qnnOfficialArm64-benchmark.apk` | không có model | upload cùng một Appium ZIP |
| App chính chạy NPU | `app-qnnOfficialArm64-debug.apks` | NPU repository trong install-time asset split | cài bằng Bundletool trong Interactive Session |

Chạy repository/runtime gates trước khi tạo package:

```bash
./gradlew :app:verifyModelRepository
./gradlew :app:verifyQnnRuntimePackageInputs
```

### Automated Job benchmark

Build APK mỏng một lần:

```bash
./gradlew :app:assembleQnnOfficialArm64Benchmark
```

Output cần upload:

```text
app/build/outputs/apk/qnnOfficialArm64/benchmark/app-qnnOfficialArm64-benchmark.apk
```

Đóng Appium ZIP cho từng model từ cùng canonical repository:

```bash
python tools/qdc-appium/package_benchmark.py \
  --model zipformer \
  --model-repository modelassets/src/main/assets/model-repository \
  --output build/qdc-appium/zipformer-appium.zip

python tools/qdc-appium/package_benchmark.py \
  --model vpcd \
  --model-repository modelassets/src/main/assets/model-repository \
  --output build/qdc-appium/vpcd-appium.zip
```

Trong QDC **New Automated Job**, chọn `Appium (Python)` rồi upload:

- trường application: `app-qnnOfficialArm64-benchmark.apk`;
- trường test package: chỉ một trong hai Appium ZIP;
- chạy Zipformer và VPCD thành hai jobs riêng.

APK benchmark chỉ chứa Android runtime/QNN libraries. FP32, `EPContext`,
`model.bin` và fixtures nằm trong Appium ZIP, được Appium đẩy vào external files
trước khi activity chạy.

### CPU control của app chính

```bash
./gradlew :app:assembleCpuCompatDebug \
  :app:assembleCpuCompatDebugAndroidTest
```

Outputs:

```text
app/build/outputs/apk/cpuCompat/debug/app-cpuCompat-debug.apk
app/build/outputs/apk/androidTest/cpuCompat/debug/app-cpuCompat-debug-androidTest.apk
```

CPU APK chứa filtered FP32 repository và có thể cài trực tiếp trong Interactive
Session. Instrumentation APK chỉ cần khi chạy device contract tests.

### App chính QNN HTP

App chính dùng Android App Bundle (AAB) vì model repository được giao qua
install-time asset pack. Không upload AAB như APK và không lấy benchmark APK để
thay thế app chính.

```bash
./gradlew :app:bundleQnnOfficialArm64Debug \
  :app:assembleQnnOfficialArm64DebugAndroidTest

"$JAVA_HOME/bin/java" -jar <BUNDLETOOL_JAR> build-apks \
  --bundle=app/build/outputs/bundle/qnnOfficialArm64Debug/app-qnnOfficialArm64-debug.aab \
  --output=build/qdc-device/app-qnnOfficialArm64-debug.apks \
  --overwrite
```

`JAVA_HOME` phải trỏ tới JDK 21 đang chạy Gradle. Không gọi Java 8 còn sót trên
system `PATH`; Bundletool sẽ dừng trước khi tạo split set.

Outputs:

```text
build/qdc-device/app-qnnOfficialArm64-debug.apks
app/build/outputs/apk/androidTest/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug-androidTest.apk
```

Khi Interactive Session đã có ADB tunnel, cài toàn bộ split set và instrumentation:

```bash
"$JAVA_HOME/bin/java" -jar <BUNDLETOOL_JAR> install-apks \
  --apks=build/qdc-device/app-qnnOfficialArm64-debug.apks

adb install -r \
  app/build/outputs/apk/androidTest/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug-androidTest.apk
```

`build-apks` ở trên dùng debug signing cho device validation. Release delivery
phải đi qua signing configuration được quản lý ngoài repository; không đưa
keystore hoặc secret vào command/documentation.

### Package inventory trước khi cấp phát device

```bash
unzip -l \
  app/build/outputs/apk/cpuCompat/debug/app-cpuCompat-debug.apk \
  | rg 'assets/model-repository/'

unzip -l \
  app/build/outputs/apk/qnnOfficialArm64/benchmark/app-qnnOfficialArm64-benchmark.apk \
  | rg 'assets/model-repository/'

unzip -l build/qdc-device/app-qnnOfficialArm64-debug.apks \
  | rg 'asset-slices/modelassets-master.apk|splits/base-arm64_v8a.apk'
```

Kết quả mong đợi:

- CPU APK có FP32 model repository;
- benchmark APK không trả về model-repository entry;
- APKS có `asset-slices/modelassets-master.apk` và ARM64 split.

QNN bundle đặt NPU repository trong install-time asset pack. Base split không
được dùng để suy luận rằng model đã được package; phải kiểm tra cả APKS.

## Device workflow

Chỉ cấp phát QDC sau khi host gates và package inventory xanh.

1. Ghi device fingerprint, Android version, chipset/HTP và QNN runtime.
2. Cài QNN bundle splits và instrumentation APK.
3. Đối chiếu packaged checksum với canonical repository.
4. Chạy strict repository/session instrumentation.
5. Chạy năm Zipformer và năm VPCD benchmark fixtures.
6. Chạy mười bundled audio samples qua app chính.
7. Thu logcat, QNN profile, result JSON, screenshot, timing và memory.
8. Kết thúc session ngay khi evidence đã tải đủ.

SSH key chỉ truyền qua `<QDC_SSH_KEY>`. Không đọc, in, upload hoặc ghi absolute key path vào repo/log.

## Failure rules

- `EPContext` load fail trên đúng target: ghi fingerprint/QNN error và dừng; không tự compile lại.
- CPU fallback hoặc không thấy HTP execution: comparison invalid.
- Checksum khác: không ghép support component/artifact từ nguồn khác.
- Output khác golden hoặc collapse: không promote.
- VPCD Appium ZIP bị giới hạn kích thước: lưu upload evidence; không tách CPU/NPU sang hai thiết bị rồi công bố speedup.

AI Hub compile success không đồng nghĩa Android deployment success. Promotion cần provenance, package truth, strict HTP placement, fixture parity và main-app smoke cùng đạt.
