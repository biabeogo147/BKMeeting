# Source-Code Guide

Guide này chỉ dẫn call chain và public contracts cần hiểu. Không cố liệt kê mọi function.

## Call chain chuẩn

```text
MainActivity
→ AsrViewModel
→ AsrEngineFactory
→ StreamingAsrOrchestrator
→ StreamingInferenceEngine
→ BeamSearchTransducerDecoder
→ PunctuationRuntime / PunctuationInferenceEngine
→ OrtSessionOptionsFactory / QNN runtime
```

## Đọc code theo thứ tự

### UI và session ownership

1. `MainActivity.java`: bind selector/buttons/output views, chuyển user action sang ViewModel, render state.
2. `AsrViewModel.java`: giữ session config, catalogs, engine lifecycle và chuyển `RecognitionEvent` thành `AsrUiState`/`AsrUiEffect`.
3. `RecognitionSessionConfig.java`, `AsrConfig.java`, `PostProcessConfig.java`: aggregate contract giữa UI và runtime.

Debug ở đây khi state hoặc selector sai nhưng model chưa chắc đã chạy. Test gần nhất: `AsrViewModelTest`, catalog tests và instrumentation UI.

### Streaming orchestration

1. `AsrEngineFactory.java`: điểm tạo implementation của `SpeechRecognizerEngine`.
2. `StreamingAsrOrchestrator.java`: audio queue, backpressure, VAD segment, partial scheduling, finalization và punctuation promotion.
3. `MicrophoneCapturer.java` / `SampleAudioFrameExtractor.java`: hai nguồn audio có cùng `AudioFrame` contract.
4. `WebRtcVadProcessor.java` / `SegmentAssembler.java`: quyết định và tích lũy segment.

Debug ở đây khi partial bị trễ, sample timeline sai, state không kết thúc hoặc punctuation future không được drain. Test gần nhất: `StreamingAsrOrchestratorTest`, sample-flow instrumentation và perf contract tests.

### Zipformer inference

1. `StreamingInferenceEngine.java`: feature buffering, snapshot/reuse, encoder invocation và decode metrics.
2. `ZipformerEncoderInputPreparer.java`: fixed-shape padding/mask/input contract.
3. `BeamSearchTransducerDecoder.java`: encoder output length, beam state, decoder/joiner loop và checkpoints.
4. `BpeTokenizer.java`: token ID thành text.
5. `OnnxSessionManager.java`: mở/đóng ba sessions theo resolved bundle.

Debug graph/I/O mismatch ở preparer/inspector trước; debug transcript ở decoder/tokenizer; debug provider ở session manager/runtime. Test gần nhất mang cùng tên class hoặc `StreamingInferencePerfContractTest`.

### Punctuation inference

1. `PunctuationRuntime.java`: strategy-level contract và public processing API.
2. `PunctuationProcessor.java`: fast candidate/refine orchestration.
3. `PunctuationInferenceEngine.java`: autoregressive model invocation và restored output.
4. `OrtPunctuationTokenizer.java`, `OrtTokenizerSessionManager.java`: tokenizer sessions luôn thuộc CPU orchestration.
5. `PunctuationOnnxSessionManager.java`: model session/provider boundary.

Debug punctuation collapse/early end ở engine; debug latency/strategy ở processor/runtime; debug provider ở session manager. Test gần nhất: `PunctuationInferenceEngineTest`, `PunctuationRuntimeTest` và strict-device VPCD test.

### Bundle và provider

1. `AsrModelCatalog.java`, `PunctuationModelCatalog.java`: lựa chọn nào xuất hiện theo target profile.
2. `ModelPathResolver.java`, `PunctuationModelPathResolver.java`: namespace → model paths.
3. `ModelBundleAssetResolver.java`, `ModelBundleManifest.java`, `AiHubIoContract.java`: manifest/I/O/checksum contract.
4. `DefaultLaneSelector.java`, provider-assignment classes: component nào CPU hoặc QNN.
5. `OrtSessionOptionsFactory.java`, `QnnProviderOptions.java`, `QnnRuntimeBootstrap.java`: session options, strict fallback policy và runtime bootstrap.

Không sửa catalog để che bundle lỗi. Không sửa provider assignment dựa trên display name. Test manifest/checksum trước, rồi session options, cuối cùng strict device placement.

## Benchmark call chain

```text
Appium request JSON
→ BenchmarkActivity
→ BenchmarkRequest / BenchmarkConfiguration
→ OrtModelBenchmarkSession
→ fresh ONNX Runtime session
→ warm-up
→ 100 timed OrtSession.run calls
→ quality validation ngoài timing
→ BenchmarkResult JSON
```

Code ở `app/src/benchmark/` không được import production UI và APK benchmark không chứa `modelassets`. `tools/qdc-appium/` chỉ điều phối device, schedule và result collection.

## Trình tự debug khuyến nghị

```text
config/catalog
→ bundle manifest + checksum
→ I/O shape/dtype
→ provider/session creation
→ single model invocation
→ decode/strategy loop
→ orchestrator lifecycle
→ UI rendering
```

Đi từ contract tĩnh tới runtime động giúp tránh sửa UI khi lỗi thực sự là artifact hoặc gán “NPU” cho session đã fallback CPU.

## Thêm extension đúng boundary

- Model option mới: upstream artifact + manifest trước; sau đó catalog/resolver/provider tests và docs operations.
- Runtime strategy mới: `postprocess` hoặc `asr/pipeline`, quality/perf contract tests và [Architecture](architecture.md).
- Execution mode/provider mới: `runtime`, package validation, physical-device proof và [Qualcomm NPU operations](qualcomm-npu-operations.md).
- Benchmark metric mới: request/result schema, statistics tests, Appium parser và [QDC Appium benchmark](qdc-appium-benchmark.md).
