# QNN Runtime Validation — 2026-06-22

## Android execution truth

Official Android lane đã được xác minh trên Snapdragon 8 Gen 2 với:

- `AiHubZipformerQnnHtpStrictDeviceTest`;
- `AiHubVpcdQnnHtpStrictDeviceTest`;
- `QnnOfficialPrecompiledLaneSmokeTest`.

Kết luận: shipping proof nằm ở app-owned strict/session và smoke paths, không nằm ở standalone native probe hoặc emulator. `cpuCompat` là control path; `qnnOfficialArm64` là Snapdragon validation/deployment path.

## User-flow truth

CPU/emulator smoke chứng minh realtime output xuất trong trạng thái running, final còn trống; khi kết thúc, realtime được clear và punctuated final xuất hiện. Đây là shared UI contract, không phải NPU evidence.

## Release packaging truth

Offline model payload vượt giới hạn thực tế của single-APK delivery:

- release AAB khoảng `3.13 GB`;
- extracted install-time asset split khoảng `3.53 GB`;
- monolithic debug APK lịch sử khoảng `4.45 GB`.

Direct single-APK install/parse đã fail. Vì vậy supported release contract là:

```text
AAB → install-time modelassets split → APKS/device install
```

`:app:assembleQnnOfficialArm64Release` bị chặn có chủ đích. Muốn một APK duy nhất phải thay đổi packaging architecture, payload size hoặc distribution constraints; không thể chỉ đổi Gradle task.

## Retained decision

- ONNX Runtime QNN 1.24.3 + Qualcomm runtime 2.45.0 là maintained package contract.
- Strict HTP placement và quality output là điều kiện promotion.
- AI Hub `EPContext` + external context bytes phải được stage như một artifact pair theo checksum.
- Automated model benchmark bổ sung performance truth nhưng không thay app-flow smoke.
