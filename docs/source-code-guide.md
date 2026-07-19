# Source-Code Guide

Guide này mô tả public contracts và call chain nên đọc; không liệt kê mọi function.

## Reading order

```text
MainActivity
→ AsrViewModel
→ AsrEngineFactory
→ StreamingAsrOrchestrator
→ ModelPathResolver / PunctuationModelPathResolver
→ ModelArtifactRepository
→ StreamingInferenceEngine / PunctuationRuntime
→ ONNX Runtime CPU hoặc QNN HTP
```

## UI và session

- `MainActivity.java`: bind controls và render state. Không sở hữu model selection.
- `AsrViewModel.java`: session lifecycle, sample selection, state/effect mapping.
- `RecognitionSessionConfig.java`: aggregate ASR, punctuation và UI config.
- `DefaultLaneSelector.java`: build/device surface thành CPU hoặc strict HTP runtime.

Khi UI báo sai model, kiểm tra resolved artifact diagnostics thay vì thêm selector hoặc display-name mapping.

## Artifact boundary

Đọc theo thứ tự:

1. `ModelArtifactIndex`: parse index và tìm model/configuration.
2. `RuntimeSurfaceModelPolicy`: chọn đúng artifact cho CPU hoặc QNN surface.
3. `ModelArtifactManifest`: component roles và I/O/runtime metadata.
4. `ModelArtifactRepository`: copy asset theo checksum và trả `ResolvedModelArtifact`.
5. Hai path resolver: chuyển role thành typed paths cho ASR/VPCD.

Test tương ứng nằm trong `app/src/test/java/com/navis/bkacs/modelartifact/` và path-resolver tests. Khi thêm component role, sửa manifest producer upstream, parser/test Android và tài liệu repository trong cùng task.

## Zipformer

- `StreamingInferenceEngine`: feature buffer, fixed-shape encoder invocation và decode metrics.
- `ZipformerEncoderInputPreparer`: pad input và dtype theo I/O contract.
- `BeamSearchTransducerDecoder`: decoder/joiner loop và beam checkpoints.
- `OnnxSessionManager`: tạo encoder/decoder/joiner sessions theo provider của component.

Debug theo thứ tự: manifest shape/dtype → prepared tensor → encoder output → decoder/joiner → token text.

## VPCD

- `PunctuationRuntime`: public behavior và fail-fast lifecycle.
- `PunctuationProcessor`: strategy orchestration.
- `PunctuationInferenceEngine`: model invocation và autoregressive restore.
- `OrtPunctuationTokenizer` / `OrtTokenizerSessionManager`: CPU tokenizer.
- `PunctuationOnnxSessionManager`: VPCD model provider.

Debug theo thứ tự: tokenizer IDs/masks → fixed shapes → first decoder steps → end token → restored text.

## Benchmark

```text
package_benchmark.py
→ filter shared model repository by model + benchmark surface
→ Appium run_model_benchmark
→ BenchmarkActivity
→ ModelArtifactDirectoryRepository
→ OrtModelBenchmarkSession
→ 10 warm-up + 100 timed runs
→ quality validation + profile evidence
```

Benchmark APK không chứa model. Mỗi Appium ZIP chứa hai representations của đúng một model từ cùng canonical repository.

## Where to change

| Mục tiêu | Source chính | Test bắt buộc |
|---|---|---|
| model/configuration mới | upstream repository producer + `RuntimeSurfaceModelPolicy` | index/manifest/package/device |
| provider behavior | session managers + runtime | provider unit + strict Snapdragon |
| ASR decode | inference/decoder | decoder, perf contract, fixture parity |
| punctuation | postprocess runtime/model | tokenizer, inference, restored output |
| packaging | app Gradle + `tools/model_repository_assets.py` | APK/AAB inventory |
| benchmark | benchmark source set + `tools/qdc-appium` | schema, schedule, fake adb, physical smoke |

Không thêm path compatibility hoặc alias cho artifact cũ; Git history và historical evidence là nơi tra cứu.
