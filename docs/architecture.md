# Architecture

Trong cùng repo, [module Python](model-engineering/architecture.md) chuẩn bị và kiểm tra mô hình. [Android](android/source-code-guide.md) đọc artifact từ `modelassets/`. Hai bên dùng chung index và manifest v2. Mọi runtime surface cùng đọc một model repository; filename và thư mục không được dùng để suy ra precision hoặc provider.

## System context

```mermaid
flowchart LR
    V["VLSP / retained fixtures"] --> P["model-engineering"]
    P --> A["AIMET quantization"]
    A --> H["Qualcomm AI Hub compile"]
    P --> R["Canonical model repository"]
    H --> R
    R --> G["Gradle surface filtering"]
    G --> C["CPU app: FP32"]
    G --> N["QNN app: EPContext + CPU support"]
    R --> B["Appium ZIP: FP32 + NPU + fixtures"]
    C --> UI["BKMeeting main flow"]
    N --> UI
    B --> Q["QDC model benchmark"]
```

## Dependency boundaries

```mermaid
flowchart TD
    UI["MainActivity / AsrViewModel"] --> API["RecognitionSessionConfig"]
    API --> PIPE["StreamingAsrOrchestrator"]
    PIPE --> ASR["StreamingInferenceEngine / decoder"]
    PIPE --> PUNC["PunctuationRuntime"]
    ASR --> PATH["ModelPathResolver"]
    PUNC --> PPATH["PunctuationModelPathResolver"]
    PATH --> REPO["ModelArtifactRepository"]
    PPATH --> REPO
    REPO --> INDEX["model-index.json + manifest v2"]
    ASR --> PROVIDER["ONNX Runtime CPU / QNN HTP"]
    PUNC --> PROVIDER
```

UI không mở model. Resolver không hardcode namespace. Provider assignment đọc `execution_target` của từng component trong manifest.

## Canonical repository

`model-index.json` ánh xạ model, configuration, artifact ID, representation, execution target và build surfaces. Manifest v2 sở hữu component role, relative path, SHA-256, precision, shape, provider, provenance và validation result.

Bốn artifact được phép:

- Zipformer FP32 CPU.
- Zipformer AIMET signed 8-bit weight, signed 16-bit activation, encoder MatMul, AI Hub QNN HTP.
- VPCD FP32 CPU.
- VPCD AIMET signed 8-bit weight, signed 16-bit activation, encoder MatMul, AI Hub QNN HTP.

Compiled ONNX phải đúng retained checksum:

- Zipformer: `8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d`.
- VPCD: `c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4`.

## Runtime sequence

```mermaid
sequenceDiagram
    participant UI as MainActivity
    participant VM as AsrViewModel
    participant O as StreamingAsrOrchestrator
    participant R as ModelArtifactRepository
    participant ASR as Zipformer
    participant P as VPCD
    UI->>VM: chạy sample hoặc streaming
    VM->>O: tạo session theo build surface
    O->>R: resolve Zipformer và VPCD
    R-->>O: descriptors + checksummed component files
    O->>ASR: audio chunks / finalize
    ASR-->>O: partial và raw final
    O->>P: khôi phục dấu câu
    P-->>O: final output
    O-->>VM: immutable state/effect
    VM-->>UI: render
```

QNN build dùng strict HTP và cấm CPU fallback cho primary NPU components. Lỗi Zipformer hoặc VPCD chặn session; không bỏ punctuation hoặc đổi provider ngầm.

## Model data flow

Zipformer nhận log-Mel fixed shape `1×2009×80`. CPU surface chạy encoder, decoder và joiner FP32. QNN surface chạy compiled encoder trên HTP; decoder, joiner và token assembly vẫn FP32 CPU. Graph source có 278 encoder `MatMul`.

VPCD nhận source `1×384` và decoder `1×64`. QNN artifact quantize 96 encoder `MatMul`; 168 decoder `MatMul` và một language-model-head `MatMul` giữ FP32 trong source quantization contract. Android chạy compiled model invocation trên HTP, còn tokenizer và autoregressive loop trên CPU.

## Representations

| Representation | Surface | Nội dung |
|---|---|---|
| `onnx-fp32-fixed-shape` | CPU app, benchmark CPU | FP32 ONNX và CPU support |
| `onnx-epcontext-external-binary` | QNN app, benchmark NPU | `EPContext` ONNX + `model.bin` và CPU support |
| model repository | handoff | index, manifests, components, fixtures |
| install-time asset pack | QNN release/debug bundle | filtered QNN repository |

Không còn benchmark-only Quantize/Dequantize (QDQ) representation trong current workflow.

## Truth boundaries

| Truth | Chứng minh được |
|---|---|
| Model pipeline | graph, shape, checksum, provenance, fixture golden |
| Gradle package | đúng artifact subset và không rò bytes sang surface khác |
| Android CPU | shared app flow và CPU inference |
| QDC benchmark | model invocation latency/memory và strict HTP placement |
| Main app trên Snapdragon | artifact load, full decode/punctuation flow và UI output |

AI Hub compile hoặc package name không tự chứng minh live NPU. Claim HTP cần strict session, không fallback và profiling/device evidence.
