# Codebase Overview

Tai lieu nay tong hop cau truc codebase BKMeeting sau khi refactor ASR va punctuation runtime.

## 1) Muc tieu cua codebase

Ung dung hien tai cung cap:
- Streaming ASR tren Android
- Chon ASR model tu UI
- Chon punctuation model tu UI
- Post-process runtime duoc tach rieng de san sang cho model asset-backed sau nay

## 2) Package chinh

### `com.navis.bkacs`
- `MainActivity`
- Dieu phoi UI, spinner model, start/stop, sample test

### `com.navis.bkacs.asr.api`
- `RecognizerConfig`
- `RecognitionEvent`
- `SpeechRecognizerEngine`
- `RecognizerState`
- `AsrConfigLoader`
- Dinh nghia config va contract giao tiep giua UI va engine

### `com.navis.bkacs.asr.audio`
- `AudioFrame`
- `AudioPreprocessor`
- `LogMelFeatureExtractor`
- `MicrophoneCapturer`
- `SampleAudioFrameExtractor`
- Xu ly input audio va feature extraction

### `com.navis.bkacs.asr.vad`
- `WebRtcVadProcessor`
- `SegmentAssembler`
- `VadDecision`
- Cat segment speech truoc khi dua vao inference

### `com.navis.bkacs.asr.decoder`
- `BeamSearchTransducerDecoder`
- Chua logic decoder/joiner cho transducer model

### `com.navis.bkacs.asr.model`
- `StreamingInferenceEngine`
- `OnnxSessionManager`
- `OnnxModelInspector`
- `DecodeResult`
- Runtime inference ASR su dung ONNX

### `com.navis.bkacs.asr.pipeline`
- `StreamingAsrOrchestrator`
- `AsrEngineFactory`
- `BackpressurePolicy`
- Dieu phoi end-to-end pipeline ASR

### `com.navis.bkacs.asr.catalog`
- `AsrModelCatalog`
- Danh sach ASR model hien co cho UI

### `com.navis.bkacs.asr.tokenizer`
- `BpeTokenizer`
- Decode token ids thanh text

### `com.navis.bkacs.postprocess.catalog`
- `PunctuationModelCatalog`
- Danh sach punctuation model cho UI

### `com.navis.bkacs.postprocess.runtime`
- `PunctuationRuntime`
- `PunctuationProcessor`
- `AssetBackedPunctuationRuntime`
- `PassthroughPunctuationProcessor`
- Tang runtime cho punctuation model

### `com.navis.bkacs.model.runtime`
- `ModelPathResolver`
- Ha tang chung de copy va resolve ASR model tu assets sang internal storage

## 3) Luong khoi tao app

1. `MainActivity.onCreate()` nap `asr_config.json` bang `AsrConfigLoader`
2. UI khoi tao spinner ASR model va punctuation model
3. App tu `initializeEngine()` ngay sau khi setup xong UI
4. Engine duoc tao qua `AsrEngineFactory.create(...)`
5. `StreamingAsrOrchestrator.initialize(...)` tao toan bo pipeline runtime

## 4) Luong ASR runtime

1. `MainActivity.startRecognition()` goi `engine.start()`
2. `StreamingAsrOrchestrator` nhan `AudioFrame` tu microphone
3. Audio di qua preprocess, queue, VAD
4. `StreamingInferenceEngine.acceptAudioChunk(...)` trich xuat feature log-mel
5. `BeamSearchTransducerDecoder` chay encoder/decoder/joiner ONNX
6. `tokenIds` duoc dua qua `PunctuationRuntime`
7. Ket qua duoc emit thanh `RecognitionEvent.PartialResult` hoac `RecognitionEvent.FinalResult`

## 5) Luong chon model trong UI

### ASR model
- Nguon du lieu: `AsrModelCatalog`
- Khi user doi spinner ASR:
  - `MainActivity` cap nhat `selectedModel`
  - app recreate engine va initialize lai
- Day la hot-swap o muc UX, nhung duoc thuc hien bang recreate engine de an toan

### Punctuation model
- Nguon du lieu: `PunctuationModelCatalog`
- Khi user doi spinner punctuation:
  - `MainActivity` goi `StreamingAsrOrchestrator.updatePostProcessModel(...)`
  - `StreamingInferenceEngine` cap nhat `PunctuationRuntime`
- Khong can recreate ASR engine

## 6) Trang thai punctuation hien tai

- Punctuation da co domain va runtime rieng
- `assets://vietnamese-punc-cap-denorm-v1` da duoc nhan dien boi `AssetBackedPunctuationRuntime`
- Runtime nay hien la placeholder
- Chua co:
  - copy ca folder asset ra local
  - inference runtime cho `model.safetensors`
  - ONNX runtime cho punctuation

## 7) Tai san model

### ASR model
- Nam trong `app/src/main/assets/...`
- Duoc copy ra internal storage qua `ModelPathResolver`
- ONNX session duoc tao boi `OnnxSessionManager`

### Punctuation model
- Hien co asset `app/src/main/assets/vietnamese-punc-cap-denorm-v1`
- Chua co buoc prepare local folder
- Chua co runtime inference that

## 8) Cac file docs lien quan

- `docs/asr-config.md`
- `docs/asr-input-output-pipeline.md`
- `docs/asr-postprocess-design.md`
- `docs/asr-unit-test-plan.md`

## 9) Huong phat trien tiep theo

- Them asset-folder preparer cho punctuation model
- Tao descriptor rieng cho punctuation model neu can metadata ro hon
- Quy hoach test cho `PunctuationRuntime` va `AssetBackedPunctuationRuntime`
- Bo sung Gradle wrapper de build/test nhat quan hon trong moi truong local va CI
