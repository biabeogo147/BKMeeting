# Phan tich pipeline input/output cua ASR model

## 1) Diem nhan input tu nguoi dung

### A. Input microphone real-time
- `MainActivity.checkPermissionAndStart()` kiem tra quyen roi goi `startRecognition()`.
- `startRecognition()` dam bao engine da duoc tao, sau do goi `engine.start()`.
- `StreamingAsrOrchestrator.start()` bat microphone va nhan `AudioFrame` lien tuc.

### B. Input file mau
- `MainActivity` goi `AsrViewModel.runSampleTest()`.
- `AsrViewModel` goi `SpeechRecognizerEngine.runSample(...)`.
- `StreamingAsrOrchestrator` doc asset audio va xu ly noi bo.

## 2) Pipeline truoc khi vao ASR model

### Buoc 1: Queue va backpressure
- `StreamingAsrOrchestrator.enqueueFrame(...)` dua frame vao queue.
- Khi queue day, chinh sach mac dinh la `DROP_OLDEST`.

### Buoc 2: Audio preprocess
- `AudioPreprocessor.process(...)` hien tai van la passthrough.
- Code da co diem hook cho AEC/NS/AGC.

### Buoc 3: VAD
- `WebRtcVadProcessor.process(...)` phan loai `SPEECH`, `END_OF_SEGMENT`, `NON_SPEECH`.
- Neu `enableVad = false`, frame di thang vao inference.

### Buoc 4: Feature extraction
- `StreamingInferenceEngine.acceptAudioChunk(...)` gom sample vao `sampleBuffer`.
- `LogMelFeatureExtractor.extract(...)` tao log-mel features dua vao `featureBuffer`.

## 3) Input duoc dua vao model nhu the nao

### A. ASR model
- `StreamingInferenceEngine.decodePartial()` va `finalizeSegment()` lay `featureBuffer`.
- `BeamSearchTransducerDecoder.encodeFeatures(...)` chay encoder ONNX.
- Vong lap decoder/joiner sinh `tokenIds`.

### B. Vong doi load model
- `com.navis.bkacs.asr.storage.ModelPathResolver.resolveModelPaths()` copy ASR model tu assets sang internal storage.
- `OnnxSessionManager.load(...)` tao session encoder, decoder, joiner.
- `StreamingAsrOrchestrator.initialize(...)` tao `StreamingInferenceEngine`.

## 4) Xu ly output sau model

### Buoc 1: Token -> text goc
- `BpeTokenizer.decode(...)` bien `tokenIds` thanh text.

### Buoc 2: Post-process runtime
- `StreamingInferenceEngine` khong goi heuristic truc tiep nua.
- `StreamingAsrOrchestrator` goi `PunctuationRuntime.process(...)` sau khi nhan `DecodedTokensResult`.
- `PunctuationRuntime` chon processor theo `PostProcessConfig.ModelConfig`:
  - `assets://...` -> `AssetBackedPunctuationRuntime`
  - cac truong hop khac -> `PassthroughPunctuationProcessor`

### Buoc 3: Emit event ve UI
- Partial -> `RecognitionEvent.PartialResult`
- Final -> `RecognitionEvent.FinalResult`
- `AsrViewModel` reduce event thanh `AsrUiState`
- `MainActivity` observe va render `AsrUiState`

## 5) Luong chon model trong UI

### A. ASR model
- UI dung `AsrModelCatalog`.
- Khi doi spinner ASR, `AsrViewModel` se reconfigure engine.
- Khong con nut `Init`.

### B. Punctuation model
- UI dung `PunctuationModelCatalog`.
- Khi doi spinner punctuation, `AsrViewModel` goi `updatePostProcessModel(...)` tren engine.
- Hien tai punctuation asset-backed moi la placeholder runtime, chua chay model that.

## 6) Tom tat luong end-to-end
1. User noi vao mic hoac chay sample test.
2. Audio di qua queue, preprocess, VAD, feature extraction.
3. Feature di vao encoder/decoder/joiner ONNX cua ASR.
4. Decoder tra `tokenIds`.
5. `PunctuationRuntime` xu ly `tokenIds`.
6. UI nhan event va hien thi ket qua.
