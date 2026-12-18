# QDC Appium Model Benchmark

Workflow đo FP32 CPU và post-compile NPU trên cùng physical device cho từng model. Đây là model-level benchmark, không phải app end-to-end.

## Shared repository contract

App chính và benchmark cùng đọc `modelassets/src/main/assets/model-repository`. Appium package builder lọc theo `model=zipformer|vpcd` và `surface=benchmark`; không nhận payload/model path độc lập.

Mỗi package chứa:

- `model-index.json` chỉ có hai descriptors của model;
- manifest v2 và checksummed components;
- năm canonical fixtures;
- Appium orchestration/test source.

Benchmark APK không chứa model.

## Configurations

1. `fp32-fixed-shape-onnxruntime-cpu`
2. `aimet-int8-int16-encoder-matmul-aihub-qnn-htp`

FP32 chạy ONNX Runtime CPU. NPU chạy `EPContext` ONNX + `model.bin`, QNN HTP strict và cấm CPU fallback.

## Schedule

```text
Round 1: FP32 CPU → NPU
Round 2: NPU → FP32 CPU
Round 3: FP32 CPU → NPU
```

Mỗi model có sáu fresh processes. Mỗi process chạy 10 warm-up và 100 timed `OrtSession.run()` calls. Tensor load, quality validation và aggregation nằm ngoài timing.

## Request và result

Request ghi model, configuration, representation, provider, `model_repository_directory`, fixture manifest, run index và iteration counts. Đường dẫn fixture manifest được resolve từ benchmark payload; các tensor path bên trong manifest luôn được resolve từ canonical model-repository root. Hai boundary này không được nhập làm một vì package Appium đặt repository dưới `benchmark/model-repository`.

Result ghi artifact ID, model-index checksum, provider, strict fallback state, profile checksum, quality contract, 100 latency observations, session creation time, Proportional Set Size memory và device fingerprint.

Mỗi configuration có artifact ID riêng nhưng tất cả sáu results phải dùng cùng filtered model-index checksum.

## Quality and placement

- Zipformer: decoder/joiner chung ngoài timing, transcript parity `5/5`.
- VPCD: first-five teacher-forced top-1 `25/25`; restored-output validation nằm ngoài timed invocation.
- NPU: `libQnnHtp.so`, CPU fallback disabled và profile có QNN Execution Provider node.

Comparison chỉ valid khi đủ ba repetitions/configuration, mỗi repetition có 100 latency hữu hạn, cùng device, đúng checksum và quality/placement đạt.

## Package

Build model-free benchmark APK:

```bash
./gradlew :app:verifyModelRepository \
  :app:verifyQnnRuntimePackageInputs \
  :app:assembleQnnOfficialArm64Benchmark
```

APK upload vào trường application của QDC Automated Job:

```text
app/build/outputs/apk/qnnOfficialArm64/benchmark/app-qnnOfficialArm64-benchmark.apk
```

Sau đó tạo một Appium ZIP cho mỗi job:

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

Trong QDC chọn `Appium (Python)`. Mỗi job nhận cùng benchmark APK nhưng chỉ một
test ZIP: Zipformer hoặc VPCD. Không upload CPU app APK, QNN main-app AAB/APKS
hoặc cả hai model ZIP trong cùng job.

Generated APK/ZIP/results nằm trong ignored `build/`. Xem
[Qualcomm NPU operations](../android/qualcomm-npu-operations.md#package-surfaces) để phân
biệt Automated Job package với CPU APK và QNN main-app split package.

Nếu activity báo `FAILED`, kiểm tra `ModelBenchmark` trong Android log trước khi gửi lại job. Lỗi path hoặc checksum là host-contract failure và phải được sửa, rebuild rồi repackage; không được coi là lỗi model/NPU.

## Metrics

Report median, p95 nearest-rank, min, max, mean, population standard deviation, median session creation time và PSS memory trên 300 observations/configuration.

Tỷ lệ chính:

- `FP32 CPU median / NPU median`.

Historical three-configuration benchmark vẫn nằm trong evidence cũ và không bị rewrite. Current benchmark không còn Quantize/Dequantize CPU configuration.

## Limits

- Zipformer timing chỉ bao encoder.
- VPCD timing chỉ bao một model invocation, không bao toàn autoregressive loop.
- Fixtures là fixed-shape canonical inputs, không phải 100 VLSP audio samples.
- Zipformer và VPCD có thể được QDC cấp hai handset khác nhau; không so latency chéo model như cùng máy.

## Canonical QDC results

Kết quả mới nhất từ shared model repository:

- Zipformer encoder: job `704740`, FP32 CPU median `536.321 ms`, strict QNN HTP median `427.413 ms`, speedup `1.255×`.
- VPCD một model invocation: job `704742`, FP32 CPU median `2,335.588 ms`, strict QNN HTP median `617.943 ms`, speedup `3.780×`.

Mỗi representation có ba fresh processes và 100 timed inferences/process. CPU và
NPU có canonical artifact ID riêng; provenance yêu cầu một identity ổn định trong
ba repetitions của từng representation, một payload checksum chung, một device
fingerprint, quality contract đạt và strict HTP placement.

Xem [canonical integration evidence](../evidence/2026-07-19-canonical-model-main-app-integration.md).
