# Codebase Overview

Tai lieu nay tong hop cau truc codebase BKMeeting sau refactor MVVM va boundary API.

## 1) Kien truc tong quan

Codebase hien tai duoc chia thanh 4 tang chinh:
- UI layer: `MainActivity`
- UI state/orchestration layer: `AsrViewModel`, `AsrUiState`
- API boundary: `SpeechRecognizerEngine`, `RecognitionSessionConfig`, `AsrConfig`, `PostProcessConfig`
- Runtime/domain layers: `asr.*`, `postprocess.*`

Muc tieu hien tai:
- `MainActivity` chi la view layer
- `AsrViewModel` lam diem vao duy nhat cho UI intents
- UI khong biet class concrete trong `asr.pipeline`
- punctuation la stage rieng sau ASR decode, khong nam trong `StreamingInferenceEngine`

## 2) Package chinh

### `com.navis.bkacs`
- `MainActivity`
- Chi con binding view, permission, observe va render state

### `com.navis.bkacs.asr.ui`
- `AsrViewModel`
- `AsrUiState`
- Quan ly engine lifecycle, model switching, sample test, va mapping event -> UI state

### `com.navis.bkacs.asr.api`
- `SpeechRecognizerEngine`
- `RecognitionEvent`
- `RecognizerState`
- `AsrConfig`
- `RecognitionSessionConfig`
- `AsrConfigLoader`
- Boundary API cho UI va session config

### `com.navis.bkacs.postprocess.api`
- `PostProcessConfig`
- Config domain rieng cho postprocess

### `com.navis.bkacs.asr.catalog`
- `AsrModelCatalog`

### `com.navis.bkacs.postprocess.catalog`
- `PunctuationModelCatalog`

### `com.navis.bkacs.asr.pipeline`
- `AsrEngineFactory`
- `StreamingAsrOrchestrator`
- `BackpressurePolicy`
- Tang orchestration ASR + postprocess stage

### `com.navis.bkacs.asr.model`
- `StreamingInferenceEngine`
- `OnnxSessionManager`
- `OnnxModelInspector`
- `DecodeResult`
- `DecodedTokensResult`
- Tang inference/decode cho ASR

### `com.navis.bkacs.asr.storage`
- `ModelPathResolver`
- ASR-specific storage/runtime helper de copy model tu assets sang internal storage

### `com.navis.bkacs.postprocess.runtime`
- `PunctuationRuntime`
- `PunctuationProcessor`
- `PassthroughPunctuationProcessor`
- `AssetBackedPunctuationRuntime`
- Tang postprocess stage

## 3) Luong UI -> ViewModel -> Engine

1. `MainActivity` tao `AsrViewModel` qua `ViewModelProvider`
2. `MainActivity` setup spinner tu data ViewModel cung cap
3. User actions di vao ViewModel:
   - `selectAsrModel`
   - `selectPunctuationModel`
   - `startRecognition`
   - `stopRecognition`
   - `runSampleTest`
4. `AsrViewModel` goi `SpeechRecognizerEngine`
5. Engine phat `RecognitionEvent`
6. `AsrViewModel` reduce event thanh `AsrUiState`
7. `MainActivity` observe `AsrUiState` va render

## 4) Luong config

### ASR
- `AsrConfig` chua:
  - audio
  - preprocess
  - pipeline
  - vad
  - inference
  - model

### Postprocess
- `PostProcessConfig` chua:
  - enabled
  - windowTokenCount
  - model

### Session
- `RecognitionSessionConfig` hop nhat `AsrConfig` va `PostProcessConfig`
- `AsrConfigLoader` doc `asr_config.json` thanh `RecognitionSessionConfig`
- `RecognitionSessionConfig` giu adapter sang `RecognizerConfig` cu cho giai doan chuyen tiep

## 5) Luong ASR runtime

1. `StreamingAsrOrchestrator.initialize(sessionConfig)`
2. `ModelPathResolver` copy model ONNX tu assets
3. `OnnxSessionManager` tao encoder/decoder/joiner sessions
4. `StreamingInferenceEngine` nhan audio chunk, tao feature, decode token ids
5. `DecodedTokensResult` duoc tra ve cho orchestrator
6. `PunctuationRuntime` xu ly `DecodedTokensResult`
7. Orchestrator emit `RecognitionEvent.PartialResult` / `FinalResult`

## 6) Trang thai punctuation hien tai

- Punctuation la stage rieng ngoai `StreamingInferenceEngine`
- `AssetBackedPunctuationRuntime` da nhan dien duoc model `assets://...`
- Hien tai van la placeholder, chua co inference that cho `model.safetensors`
- `PassthroughPunctuationProcessor` tra ve `rawText` tu ASR decode

## 7) Ghi chu quan trong

- `MainActivity` khong con:
  - giu engine
  - tu map `RecognitionEvent`
  - downcast sang `StreamingAsrOrchestrator`
- `SpeechRecognizerEngine` da mo rong de bao phu use cases UI:
  - initialize
  - reconfigure
  - update punctuation model
  - run sample
  - start/stop/release
- `StreamingInferenceEngine` khong con giu `PunctuationRuntime`

## 8) Huong tiep theo

- Them asset-folder preparer cho punctuation model
- Bo sung unit test cho:
  - `AsrViewModel`
  - `PunctuationRuntime`
  - `StreamingInferenceEngine` voi `DecodedTokensResult`
- Khi san sang backend moi, dat abstraction runtime theo provider rieng ma khong dong vao UI layer
