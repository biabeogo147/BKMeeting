# Canonical Model Repository trong BKMeeting

## Trạng thái

Host integration và model-level benchmark trên Qualcomm HTP đã đạt. Main-app physical-device run đã hoàn tất nhưng exact CPU–NPU parity chỉ đạt `8/10`; plan không được đóng và NPU artifact không được promote từ evidence này.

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

## Main-app physical-device result

Interactive Session [704755](https://qdc.qualcomm.com/reports/job/interactive/704755)
chạy trên HDK8550, Android 14/API 34, device serial `e4f08eb1`.

Strict-load test đạt trong `2.976 s`. Log chứng minh:

- `QNNExecutionProvider` và `libQnnHtp.so`;
- `libQnnHtpV73Skel.so` trên CDSP domain 3;
- retained compiled checksums đúng;
- Zipformer decoder/joiner và VPCD tokenizer giữ CPU.

Full app instrumentation:

| Surface | Elapsed cho 10 samples | Raw exact | Final exact |
|---|---:|---:|---:|
| FP32 CPU | 1,126.091 s | control | control |
| QNN HTP | 385.502 s | `8/10` | `8/10` |
| QNN HTP repeat | 393.335 s | `8/10` | `8/10` |

NPU giảm tổng instrumentation elapsed time khoảng `2.921×` so với CPU. Hai NPU
runs tự khớp raw/final `10/10`, nên runtime deterministic.

Hai mismatches:

- `sample-1`: `... HAI MƯƠI NĂM ...` thành `... HAI MƯƠI LĂM ...`; final
  đổi từ chuỗi chứa `21/12/2020, năm` thành `21/12/2025`.
- `sample-8`: NPU bỏ từ đầu `MỘT`; final đổi từ `Một số tiền...` thành
  `Số tiền...`.

Việc tạm xóa local copied encoder không tạo failure vì
`ModelArtifactRepository` kiểm tra checksum và tự materialize lại từ packaged
asset. Đây là self-healing đúng thiết kế, không được ghi nhận như controlled
fail-fast pass.

Machine-readable records nằm trong ignored
`build/qdc-device-results/main-app/`.

Evidence SHA-256:

- `cpu.json`: `ac28e9788b6b92e8587ed6ad56f44171967c3608d68c1428818c4397e12c0d68`.
- `npu.json` và `npu-repeat.json`: `4b2ee7f7fe3524e106a90cdf552dca2edd9f889899977a7c3e660f08e015fe94`.
- `comparison.json`: `b16dc7896df297c5be1860dfa8c1f3267ece557ee429d7176748306b9223a265`.

## Gate còn lại

Chưa được phép đóng active plan cho tới khi:

1. năm Zipformer fixtures chạy strict HTP và transcript parity `5/5`;
2. năm VPCD fixtures chạy strict HTP và parity contract đạt;
3. cả mười bundled audio samples đạt exact raw/final output `10/10` so với canonical FP32 golden; current result là `8/10`;
4. missing/invalid component tạo fail-fast diagnostic có model, component, artifact ID và requested provider;
5. logcat, QNN profile, output JSON và screenshots được lưu làm evidence.

Model-level benchmark hợp lệ không thay thế gate này. Hướng tiếp theo cần một
quyết định có chủ đích: cải thiện/recompile quantized Zipformer encoder để đạt
exact gate, hoặc thay đổi acceptance contract dựa trên quality metrics; không
được tự nới threshold trong plan hiện tại.
