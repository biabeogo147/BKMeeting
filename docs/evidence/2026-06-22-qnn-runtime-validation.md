# Xác minh QNN Runtime và Packaging

## Android integration truth còn hiệu lực

Historical Snapdragon strict tests đã chứng minh BKMeeting có thể package ONNX Runtime QNN 1.24.3 cùng Qualcomm runtime 2.45.0, tạo strict HTP sessions và chạy app smoke path không CPU fallback. Kết quả này chứng minh Android integration architecture, không chứng minh current clean-rebuild model bytes.

Model hiện tại cần strict run mới sau khi đúng checksum pair được stage:

- Zipformer compiled ONNX `8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d`;
- VPCD compiled ONNX `c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4`.

## Release packaging truth

Offline payload không phù hợp maintained single-release-APK path. Product delivery vẫn là:

```text
AAB → install-time modelassets split → APKS/device install
```

Historical package sizes đã được retire vì current model bytes chưa được đồng bộ vào production asset pack. Hãy đo lại AAB/split sizes sau synchronization thay vì mang forward số cũ.

## Current validity boundary

- CPU/emulator smoke chỉ chứng minh shared UI và lifecycle behavior.
- Historical strict tests chỉ chứng minh runtime/package capability.
- Current-model NPU proof cần exact checksum match, strict HTP placement, output gate và fresh device evidence.
- QDC model benchmark bổ sung performance truth nhưng không thay production app smoke.
