# Canonical Model Repository trong BKMeeting

## Trạng thái

Host integration và model-level benchmark trên Qualcomm HTP đã đạt. Main-app physical-device gate vẫn đang tiếp tục; tài liệu này không đánh dấu plan hoàn thành cho tới khi luồng app chính đạt exact output `10/10` và controlled fail-fast gate.

## Runtime contract đã kiểm chứng

App chính và benchmark cùng resolve model từ:

```text
modelassets/src/main/assets/model-repository/
```

`model-index.json` và manifest v2 quyết định component role, file, checksum, representation và execution target. Không còn model selector, catalog/path hardcode hoặc legacy bundle manifest trong current runtime.

- `cpuCompat`: Zipformer và VPCD FP32 trên ONNX Runtime CPU.
- `qnnOfficialArm64`: Zipformer encoder và VPCD model dùng post-compile `EPContext ONNX + model.bin` trên strict QNN HTP; Zipformer decoder/joiner và CPU control flow còn lại giữ CPU.
- `benchmark`: APK không chứa model; Appium package lấy đúng FP32/NPU bytes và fixtures từ repository chung.

## QDC model-level benchmark

| Model boundary | QDC job | FP32 CPU median | QNN HTP median | Speedup |
|---|---|---:|---:|---:|
| Zipformer encoder | [704740](https://qdc.qualcomm.com/reports/job/automated/704740) | 536.321 ms | 427.413 ms | **1.255×** |
| VPCD một model invocation | [704742](https://qdc.qualcomm.com/reports/job/automated/704742) | 2,335.588 ms | 617.943 ms | **3.780×** |

Mỗi configuration có ba fresh processes, 10 warm-up và 100 timed inferences/process. Cả hai comparisons hợp lệ:

- Zipformer quality contract: transcript parity `5/5`.
- VPCD quality contract: teacher-forced first-five-step top-1 `25/25`.
- NPU: `libQnnHtp.so`, CPU fallback tắt, `strict_npu=true`, HTP execution được quan sát và profile checksum được xác nhận.
- Device fingerprint: `qti/kalama/kalama:14/UKQ1.240819.001/eng.lnxbui.20240910.040454:userdebug/test-keys`.

Payload manifest SHA-256:

- Zipformer: `1d92ca2cf2db32b8a0c45598155177e1b6c5b5dda46cd23d7117145e1ddad0ee`.
- VPCD: `ea66d997b41f1a3ea83e7d20e08dbef40de8c378004922213fe27c7f5ea80026`.

Compiled ONNX SHA-256:

- Zipformer: `8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d`.
- VPCD: `c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4`.

Chi tiết statistics, repetition variance, memory và giới hạn phép đo nằm tại
`quantized-viet-asr-model/docs/evidence/2026-07-19-android-model-repository-handoff.md`.

## Packaging evidence

- Benchmark APK SHA-256: `0bd419a17a8f7162d06e8e131879de9fc9a538a0de58b60b52f10abf359db4e7`; APK không chứa production model bytes.
- Zipformer Appium ZIP SHA-256: `aba11ed75065bff1bc79924563425daad7eea17eaa4eb0c509c689d68ad2c71d`.
- VPCD Appium ZIP SHA-256: `f72f080aee832586765de44e65dfb3d496e4466131a9dee60f3159c89da1c112`.
- CPU/QNN package gates đã chứng minh CPU build không chứa NPU primary model và QNN install-time pack không chứa FP32 primary model.

## Sự cố đã khép kín

QDC job `704739` phát hiện fixture path được resolve từ outer benchmark payload thay vì canonical repository root. Commit `49ee26c` thêm regression test và sửa cả verification lẫn raw tensor loading về repository root. Sau khi rebuild, hai jobs `704740` và `704742` đều pass.

Không có model byte, quantization scope, provider default hoặc production UI nào thay đổi trong fix này.

## Gate còn lại

Chưa được phép đóng active plan cho tới khi một physical-device main-app run chứng minh:

1. năm Zipformer fixtures chạy strict HTP và transcript parity `5/5`;
2. năm VPCD fixtures chạy strict HTP và parity contract đạt;
3. cả mười bundled audio samples đạt exact raw/final output `10/10` so với canonical FP32 golden;
4. missing/invalid component tạo fail-fast diagnostic có model, component, artifact ID và requested provider;
5. logcat, QNN profile, output JSON và screenshots được lưu làm evidence.

Benchmark hiện tại chỉ đo model boundary, không thay thế streaming/UI/end-to-end app validation.
