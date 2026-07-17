# Tài liệu BKMeeting

Đây là entrypoint canonical cho developer và agent làm việc với Android runtime của BKMeeting. `docs/report/**` là một module báo cáo độc lập, không thuộc learning path này và không được dùng để suy ra trạng thái runtime hiện tại.

## Thứ tự đọc chung

1. [Root README](../README.md): repo giải quyết vấn đề gì và hai build lane chính.
2. [Working agreement](../AGENTS.md): cách lập plan, cập nhật docs và xác minh thay đổi.
3. [Getting started](getting-started.md): dựng control path và hiểu asset prerequisites.
4. [Architecture](architecture.md): data flow, ownership và các truth boundary.
5. [Source-code guide](source-code-guide.md): lần theo call chain và điểm mở rộng.
6. [Runtime configuration](runtime-configuration.md): contract cấu hình và defaults.
7. [Testing](testing.md): chọn gate phù hợp với loại thay đổi.
8. [Qualcomm NPU operations](qualcomm-npu-operations.md): đóng gói và chứng minh QNN HTP trên Snapdragon.
9. [QDC Appium benchmark](qdc-appium-benchmark.md): benchmark CPU–NPU cùng thiết bị.
10. [Evidence](evidence/README.md): current upstream model record, Android staging delta và các kết luận runtime còn hiệu lực.

## Learning path theo vai trò

Mọi vai trò đều đọc năm mục đầu. Sau đó:

- Android/UI developer: [Runtime configuration](runtime-configuration.md) → [Testing](testing.md).
- ASR/punctuation runtime developer: [Source-code guide](source-code-guide.md) → model flow trong [Architecture](architecture.md) → [Evidence](evidence/README.md).
- Qualcomm integration engineer: [Qualcomm NPU operations](qualcomm-npu-operations.md) → [Testing](testing.md) → [QDC Appium benchmark](qdc-appium-benchmark.md).
- Model/quantization engineer: đọc tài liệu của `quantized-viet-asr-model` trước, sau đó quay lại [Architecture](architecture.md) và [Qualcomm NPU operations](qualcomm-npu-operations.md) để hiểu Android handoff.
- Agent thực thi plan: [Working agreement](../AGENTS.md) → [Plan template](plans/TEMPLATE.md) → tài liệu sở hữu vùng code sắp sửa.

## Muốn thay đổi X thì đọc gì?

| Mục tiêu | Module chính | Tài liệu | Test gần nhất |
|---|---|---|---|
| UI hoặc state hiển thị | `MainActivity`, `asr/ui` | [Source-code guide](source-code-guide.md) | `AsrViewModelTest`, instrumentation UI |
| Audio, Voice Activity Detection (VAD), streaming | `asr/audio`, `asr/vad`, `asr/pipeline` | [Architecture](architecture.md) | audio/VAD/orchestrator unit tests |
| Zipformer decode | `asr/model`, `asr/decoder` | [Source-code guide](source-code-guide.md) | decoder và inference contract tests |
| Punctuation | `postprocess` | [Architecture](architecture.md) | punctuation engine/runtime tests |
| Config/default | `asr/api`, `runtime`, `baseassets` | [Runtime configuration](runtime-configuration.md) | `AsrConfigTest`, `AsrConfigLoaderTest` |
| Model bundle/asset | `modelbundle`, `modelassets` | [Qualcomm NPU operations](qualcomm-npu-operations.md) | bundle resolver/manifest tests |
| Provider CPU/QNN | `runtime` | [Qualcomm NPU operations](qualcomm-npu-operations.md) | provider assignment và strict-device tests |
| Benchmark model-level | `app/src/benchmark`, `tools/qdc-appium` | [QDC Appium benchmark](qdc-appium-benchmark.md) | benchmark unit tests và fake-device tests |

## Hoàn thành onboarding khi nào?

Một developer mới phải giải thích được:

- input đi từ UI/audio tới ASR, punctuation và UI output như thế nào;
- `cpuCompat` khác `qnnOfficialArm64` ở đâu;
- model bundle đến từ `quantized-viet-asr-model` và được kiểm chứng ở boundary nào;
- vì sao emulator không thể chứng minh NPU;
- thay đổi một module phải chạy test nào và cập nhật tài liệu nào;
- artifact Android release là Android App Bundle (AAB) với install-time asset pack, không phải một APK đơn chứa toàn bộ model.

## Quy ước tài liệu

- Canonical docs mô tả current truth; evidence giữ số đo và quyết định bền vững; plans theo dõi công việc.
- Plan hoàn tất được chuyển nguyên file từ `docs/plans/active/` sang `docs/plans/completed/`.
- Chỉ tạo canonical Markdown mới khi chưa có tài liệu hiện tại sở hữu chủ đề và phải thêm vào index này.
- Lệnh minh họa dùng Bash và chỉ mô tả thao tác đặc thù của repo.
- Dùng placeholder như `<BKMEETING_ROOT>`, `<QUANTIZED_MODEL_ROOT>`, `<ANDROID_SDK_ROOT>`; không ghi đường dẫn máy hoặc secret.
