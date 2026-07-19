# Tài liệu BKMeeting

Đây là entrypoint canonical cho developer và agent. `docs/report/**` là module báo cáo độc lập và không dùng để suy ra current runtime truth.

## Reading order

1. [Root README](../README.md)
2. [Working agreement](../AGENTS.md)
3. [Getting started](getting-started.md)
4. [Architecture](architecture.md)
5. [Source-code guide](source-code-guide.md)
6. [Runtime configuration](runtime-configuration.md)
7. [Testing](testing.md)
8. [Qualcomm NPU operations](qualcomm-npu-operations.md)
9. [QDC Appium benchmark](qdc-appium-benchmark.md)
10. [Evidence](evidence/README.md)

## Learning paths

- UI/runtime: architecture → source guide → runtime configuration → testing.
- Model integration: upstream docs → model repository contract → Qualcomm operations.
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
