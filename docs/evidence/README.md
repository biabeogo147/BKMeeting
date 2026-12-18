# Retained Evidence

Thư mục này giữ các số đo, kết luận và quyết định còn hữu ích cho current runtime. Đây không phải command log hay chronology đầy đủ; raw history vẫn có trong Git.

## Model Engineering

- [VLSP100 và compile](2026-07-15-vlsp100-quantization-compile.md)
- [Benchmark CPU và NPU](2026-07-17-qdc-appium-cpu-npu-performance.md)
- [Bàn giao model cho Android](2026-07-19-android-model-repository-handoff.md)
- [Checksum và nguồn gốc](retained-artifacts.json)

Các báo cáo có ngày tháng ghi lại kết quả ở thời điểm đo. Đối chiếu định danh và checksum trước khi so sánh. Dữ liệu QDC cục bộ nằm dưới `model-engineering/build/qdc-device-results/` và `model-engineering/build/qdc-benchmark/`.

## Reading order

1. [Canonical model main-app integration](2026-07-19-canonical-model-main-app-integration.md): shared repository contract, current CPU–NPU benchmark và các physical-device gate còn mở.
2. [Bản ghi artifact model quantized hiện tại](2026-05-24-model-quantization-and-artifact-refresh.md): canonical upstream IDs/checksums, VLSP100 quality và exact Android staging delta.
3. [Các quyết định hành vi của Streaming ASR](2026-05-23-streaming-asr-latency.md): giữ behavior decisions và retire latency values cũ.
4. [Contract Realtime Pipeline và Final Output](2026-05-24-realtime-pipeline-and-final-output.md): event/lifecycle contract không phụ thuộc model.
5. [Loại bỏ evidence hiệu năng Android VPCD legacy](2026-05-25-vpcd-realtime-acceleration.md): giải thích vì sao không reuse performance của model cũ.
6. [Xác minh QNN Runtime và Packaging](2026-06-22-qnn-runtime-validation.md): integration truth so với current-model device truth.

Model truth thuộc `docs/evidence/retained-artifacts.json` và current VLSP100 report. BKMeeting evidence sở hữu Android staging, runtime và device truth. Nếu hai nguồn không khớp, dừng tại checksum mismatch; tuyệt đối không ghép các số thành một kết quả.
