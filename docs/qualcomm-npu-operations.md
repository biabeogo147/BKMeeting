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

```bash
./gradlew :app:verifyModelRepository
./gradlew :app:assembleCpuCompatDebug
./gradlew :app:assembleQnnOfficialArm64Benchmark
./gradlew :app:bundleQnnOfficialArm64Debug
```

CPU debug lấy filtered repository vào base APK. QNN bundle đặt filtered repository trong install-time asset pack. Benchmark APK luôn model-free.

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
