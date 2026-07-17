# Architecture

BKMeeting là consumer Android của model artifacts, không phải nơi nghiên cứu quantization. Repo sở hữu UI, streaming orchestration, provider assignment, bundle resolution và evidence trên Android.

## System context

```mermaid
flowchart LR
    A["Audio hoặc sample fixture"] --> B["BKMeeting UI và streaming pipeline"]
    U["quantized-viet-asr-model"] -->|"manifest + model bytes + fixtures"| M["modelassets / benchmark payload"]
    M --> B
    B --> C["Zipformer ASR"]
    C --> D["VPCD punctuation"]
    D --> E["Realtime, raw và punctuated output"]
    U --> H["Qualcomm AI Hub compile"]
    H -->|"EPContext ONNX + model.bin"| M
    B -->|"CPU control"| CPU["ONNX Runtime CPU"]
    B -->|"strict deployment"| NPU["ONNX Runtime QNN → Qualcomm HTP"]
```

## Module dependency

```mermaid
flowchart TD
    UI["MainActivity + asr/ui"] --> API["asr/api"]
    UI --> CAT["ASR / punctuation catalogs"]
    API --> PIPE["asr/pipeline"]
    PIPE --> AUDIO["audio + VAD"]
    PIPE --> INF["asr/model + decoder"]
    PIPE --> PUNC["postprocess/runtime"]
    INF --> BUNDLE["modelbundle + storage"]
    PUNC --> BUNDLE
    INF --> RT["runtime provider setup"]
    PUNC --> RT
    BUNDLE --> ASSETS["modelassets"]
```

Luật dependency quan trọng: UI không tự mở ONNX model; model layer không tự chọn bundle namespace; provider setup không suy ra backend từ tên thư mục.

## Runtime sequence

```mermaid
sequenceDiagram
    participant UI as MainActivity
    participant VM as AsrViewModel
    participant O as StreamingAsrOrchestrator
    participant ASR as StreamingInferenceEngine
    participant P as PunctuationRuntime
    participant ORT as ONNX Runtime
    UI->>VM: start sample/live session
    VM->>O: configure + start
    O->>ORT: create sessions from bundle/provider contract
    loop audio chunks
        O->>ASR: accept features / partial decode
        ASR-->>O: partial tokens
        O-->>VM: PartialResult
    end
    O->>ASR: finalize segment
    ASR-->>O: raw text + token timestamps
    O-->>VM: RawFinalResult
    O->>P: punctuation promotion
    P->>ORT: tokenizer/model invocations
    P-->>O: restored text
    O-->>VM: FinalResult
    VM-->>UI: immutable UI state/effect
```

## Zipformer data flow

Audio PCM được chuyển thành log-Mel features, encoder chạy trên fixed-shape input, sau đó decoder/joiner thực hiện transducer beam/greedy decode. CPU bundle chạy toàn bộ components bằng CPU. Canonical clean-rebuild deployment quantize 278 encoder MatMul bằng AIMET INT8-weight/INT16-activation rồi đưa encoder lên QNN HTP; decoder và joiner vẫn là FP32 support components trên CPU. Tokenizer và transcript assembly cũng chạy CPU.

`useEncoderOutputLength` chỉ quyết định decoder có tin output-length tensor từ encoder hay dùng fallback length. Incremental partial decode tái sử dụng checkpoint; partial-decode policy chọn beam/mode cho partial và final; coalescing quyết định chạy inline hay latest-only async.

## VPCD data flow

Raw ASR text được tokenizer CPU biến thành fixed-shape IDs/masks. VPCD model thực hiện một invocation cho mỗi decoder step hoặc strategy call; autoregressive loop, tokenizer và restored-text assembly ở CPU. CPU options dùng FP32 hoặc QDQ ONNX. Compiled option dùng `EPContext` và `model.bin` trên QNN HTP nhưng vẫn cần CPU orchestration.

Asynchronous final punctuation cho phép raw final xuất hiện trước, sau đó UI nhận punctuated final khi promotion hoàn tất. Strategy như `FULL_TRANSCRIPT`, `TAIL_WINDOW`, `OVERLAP_CHUNKS`, `FAST_PROMOTE_THEN_REFINE` thuộc punctuation runtime, không phải model artifact identity.

## Artifact representations

| Representation | Được tạo ở đâu | Chạy ở đâu | Vai trò Android |
|---|---|---|---|
| FP32 fixed-shape ONNX | upstream prepare | CPU | control/reference |
| AIMET QDQ ONNX | upstream quantize/export | CPU trong benchmark hiện tại | quantized pre-compile comparison |
| `EPContext` ONNX + `model.bin` | AI Hub compile | QNN HTP trên target Snapdragon | post-compile deployment |
| Android bundle | upstream materialize + BK package | app/modelassets | manifest, components, fixtures, provenance |

`EPContext` ONNX chỉ là phần graph/context descriptor; external context bytes trong `model.bin` phải đi cùng đúng artifact. Decoder/joiner Zipformer và tokenizer/loop VPCD không biến mất sau compile.

## Canonical artifact versus staged Android bytes

`quantized-viet-asr-model` hiện sở hữu clean-rebuild artifacts: Zipformer target `mqep43d7m` với compiled ONNX checksum `8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d`, và VPCD target `mqpyjggoq` với checksum `c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4`.

BKMeeting production `modelassets` vẫn chứa compiled bytes cũ. Vì vậy architecture ở trên là target component contract; production bundle execution evidence hiện tại vẫn là legacy cho tới khi hoàn tất sync bảo toàn checksum và fresh strict-device validation. Xem [Bản ghi artifact model quantized hiện tại](evidence/2026-05-24-model-quantization-and-artifact-refresh.md).

## Truth boundaries

| Truth | Chứng minh được | Không chứng minh được |
|---|---|---|
| Local/model truth | graph, checksum, fixed shape, golden parity | Android provider placement |
| Emulator/CPU truth | shared UI, lifecycle, config, CPU inference | Qualcomm HTP |
| AI Hub compile/profile truth | target compatibility, compiled representation, hosted profile | live BKMeeting behavior |
| Android Snapdragon truth | package load, strict QNN HTP, user-flow smoke cho đúng staged checksum | quality/provenance của upstream artifact khác |
| QDC benchmark truth | model-level latency/memory cùng device | app end-to-end latency |

Một claim “NPU hoạt động” cần strict session không CPU fallback và device evidence. Một claim “app tốt hơn” cần cả quality gate lẫn user-flow/performance evidence; profile một model invocation chưa đủ.
