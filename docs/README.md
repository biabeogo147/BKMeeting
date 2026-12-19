# Tài liệu BKMeeting

Đây là entrypoint canonical cho developer và agent. `docs/report/**` là module báo cáo độc lập và không dùng để suy ra current runtime truth.

## Bộ tài liệu kỹ thuật

- [Quy tắc chung](AGENTS.md) và [từ điển](shared/DICTIONARY.md).
- [Tập I · BKMeeting Technical Report](report/main.pdf) và [hướng dẫn dựng Report](report/README.md).
- [Tập II · Quantization Guide for Qualcomm NPU](https://github.com/biabeogo147/Quantization-Guide-for-Qualcomm-NPU/tree/docs/handbook). Trong bản clone, dùng docs/quantization-guide/main.pdf tại đúng SHA của submodule. Cần quyền đọc cả hai repo.

Từ gốc BKMeeting, khởi tạo Guide và kiểm tra tài nguyên chung bằng Bash.

~~~bash
git submodule update --init --recursive
git submodule status docs/quantization-guide
python docs/shared/scripts/sync.py
~~~

Nếu chỉ dựng Report, dùng python docs/shared/scripts/sync.py --report-only. Để cập nhật, chỉnh dữ liệu trong docs/shared, chạy lại lệnh đồng bộ với --write và kiểm tra từng bản dựng. Đẩy nhánh Guide trước khi commit gitlink mới ở repo cha. Muốn trở về phiên bản đã ghi, bảo vệ thay đổi cục bộ trước rồi khởi tạo lại đúng SHA.

## Tìm theo công việc

- **Model Engineering** · [Chỉ mục](model-engineering/README.md) · [Kiến trúc](model-engineering/architecture.md) · [Zipformer](model-engineering/zipformer-recipe.md) · [VPCD](model-engineering/vpcd-recipe.md)
- **Android** · [Luồng xử lý](android/source-code-guide.md) · [Cấu hình](android/runtime-configuration.md) · [Kiểm thử](android/testing.md)
- **Benchmarking** · [VLSP](benchmarking/vlsp.md) · [QDC Appium](benchmarking/qdc-appium-benchmark.md)
- **Nghiên cứu** · [Bằng chứng](evidence/README.md) · [Kế hoạch](plans/README.md)

## Reading order

1. [Root README](../README.md)
2. [Working agreement](../AGENTS.md)
3. [Getting started](getting-started.md)
4. [Architecture](architecture.md)
5. [Source-code guide](android/source-code-guide.md)
6. [Runtime configuration](android/runtime-configuration.md)
7. [Testing](android/testing.md)
8. [Qualcomm NPU operations](android/qualcomm-npu-operations.md)
9. [QDC Appium benchmark](benchmarking/qdc-appium-benchmark.md)
10. [Evidence](evidence/README.md)

## Learning paths

- UI/runtime: architecture → source guide → runtime configuration → testing.
- Model integration: Model Engineering → model repository contract → Qualcomm operations.
- QNN/device: Qualcomm operations → testing → QDC benchmark.
- Agent executing work: working agreement → active plan → owning canonical docs.

## Change map

| Mục tiêu | Source | Doc/test |
|---|---|---|
| UI/state | `MainActivity`, `asr/ui` | source guide, ViewModel/instrumentation |
| streaming/decode | `asr/pipeline`, `asr/model`, `asr/decoder` | architecture, decoder/orchestrator tests |
| punctuation | `postprocess` | architecture, tokenizer/inference tests |
| model artifact | `modelartifact`, path resolvers | modelassets README, manifest/package tests |
| CPU/QNN provider | `runtime`, session managers | Qualcomm operations, provider/device tests |
| packaging | app Gradle, `tools/model_repository_assets.py` | testing, APK/AAB inventory |
| benchmark | benchmark source set, `tools/qdc-appium` | QDC benchmark, fake-adb/physical smoke |

Onboarding hoàn tất khi developer giải thích được: repository bắt đầu/kết thúc ở đâu; build surface chọn artifact thế nào; component nào CPU/HTP; pre/post-compile khác nhau thế nào; và vì sao host build không chứng minh NPU.
