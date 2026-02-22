# Phân tích pipeline input/output của ASR model

## 1) Điểm nhận input từ người dùng

### A. Input microphone real-time
- `MainActivity.checkPermissionAndStart()` kiểm tra quyền và gọi `startRecognition()`, sau đó `engine.start()` được gọi để bắt đầu luồng nhận audio.
- `StreamingAsrOrchestrator.start()` bật cờ `running`, gọi `microphone.start(...)` để bắt đầu capture audio chunk.
- `MicrophoneCapturer.start()` dùng `AudioRecord` đọc PCM 16-bit theo chunk (`chunkMs`), đóng gói thành `AudioFrame` và gửi vào callback `frameListener.onFrame(...)`.

**Ý nghĩa**
- Đây là cửa vào dữ liệu người dùng theo thời gian thực.
- Dữ liệu input ở mức sóng âm (PCM), chưa phải text.

### B. Input file mẫu (test)
- `MainActivity.runSampleTest()` đọc `speech/sample-1.mp3` qua `SampleAudioFrameExtractor.extractFramesFromAsset(...)` rồi đưa vào `StreamingAsrOrchestrator.runExternalFrames(...)`.

**Ý nghĩa**
- Cửa vào thay thế microphone để test pipeline với dữ liệu asset.

## 2) Pipeline xử lý trước khi vào model

### Bước 1: Đệm hàng đợi + backpressure
- `StreamingAsrOrchestrator.enqueueFrame(...)` đưa frame vào queue.
- Nếu queue đầy (`maxBufferedChunks`):
    - `DROP_OLDEST`: bỏ frame cũ nhất.
    - ngược lại: bỏ frame mới.

**Ý nghĩa**
- Chống nghẽn khi tốc độ capture > tốc độ infer.
- Đảm bảo app không bị phình bộ nhớ vô hạn.

### Bước 2: Preprocess audio
- `StreamingAsrOrchestrator.processFrame(...)` gọi `preprocessor.process(frame)`.
- `AudioPreprocessor.attach(...)` có thể bật AEC/NS/AGC theo config.
- `AudioPreprocessor.process(...)` hiện đang passthrough (trả nguyên frame).

**Ý nghĩa**
- Kiến trúc đã chừa điểm hook để lọc nhiễu/echo/gain.
- Hiện tại logic DSP trong `process()` chưa triển khai.

### Bước 3: Voice Activity Detection (VAD)
- `WebRtcVadProcessor.process(...)` dùng WebRTC VAD để phân loại:
    - `SPEECH`: đang có tiếng nói.
    - `END_OF_SEGMENT`: vừa kết thúc segment tiếng nói.
    - `NON_SPEECH`: im lặng.

**Ý nghĩa**
- Chỉ đẩy audio speech vào model, giảm compute và nhiễu.
- Cắt câu theo segment để chốt kết quả final đúng ngữ cảnh.

### Bước 4: Gom segment + nạp audio cho inference
- Với `SPEECH`:
    - `segmentAssembler.append(processed)` giữ frame thuộc câu hiện tại.
    - `inference.acceptAudioChunk(processed)` nạp mẫu audio vào engine.
    - `maybeEmitPartial(...)` bắn partial theo chu kỳ.
- Với `END_OF_SEGMENT`: gọi `flushFinalSegment()`.

**Ý nghĩa**
- Cho phép vừa stream partial vừa có kết quả final khi câu kết thúc.

### Bước 5: Trích đặc trưng (feature extraction)
- Trong `StreamingInferenceEngine.acceptAudioChunk(...)`:
    - Gom sample vào `sampleBuffer`.
    - Mỗi block đủ `160 * 16` mẫu thì gọi `LogMelFeatureExtractor.extract(...)`.
    - Feature log-mel được đẩy vào `featureBuffer`.
- `LogMelFeatureExtractor` thực hiện:
    - tiền nhấn (pre-emphasis),
    - framing + window,
    - FFT/power spectrum,
    - mel filterbank,
    - log compression.

**Ý nghĩa**
- Biến raw waveform thành biểu diễn ổn định hơn cho ASR model.
- Đây là đầu vào trực tiếp của encoder ONNX.

## 3) Vị trí input được đưa vào model

### A. Encoder input
- `StreamingInferenceEngine.decodePartial()` và `finalizeSegment()` lấy `featureBuffer` → `float[][]`.
- Gọi `decoder.encodeFeatures(features)`.
- Trong `BeamSearchTransducerDecoder.encodeFeatures(...)`:
    - flatten thành tensor input encoder (`x`, `x_lens`),
    - chạy `encoderSession.run(...)`,
    - lưu `encoderOutput` theo time-step.

**Ý nghĩa**
- Đây là điểm audio-feature chính thức đi vào mạng encoder.

### B. Decoder + Joiner (Transducer loop)
- `decodeStep()` lặp theo từng frame encoder:
    - `runDecoder(tokens)` tạo tensor token lịch sử.
    - `runJoiner(encoderFrame, decoderOut)` tạo logits vocab.
    - log-softmax + top-k token.
    - beam expansion/pruning.

**Ý nghĩa**
- Decoder dùng ngữ cảnh token trước đó.
- Joiner kết hợp thông tin acoustic + ngôn ngữ để chọn token tiếp theo.
- Beam search giữ nhiều giả thuyết để tăng độ chính xác.

## 4) Xử lý output sau model

### Bước 1: Token -> text
- `StreamingInferenceEngine` nhận `tokenIds` từ decoder.
- `BpeTokenizer.decode(tokenIds)` bỏ blank/unk, xử lý prefix BPE (`▁`, `##`) để dựng chuỗi text.

**Ý nghĩa**
- Chuyển output số (token id) thành câu đọc được.

### Bước 2: Token -> word timestamps (optional)
- Nếu `enableWordTimestamps`:
    - `TokenTimestampAligner.alignTokensToWords(...)` map token time-step sang ms, nhóm token thành word, tạo `WordTimestamp`.

**Ý nghĩa**
- Dùng cho hiển thị karaoke/highlight/tìm kiếm theo thời gian.

### Bước 3: Emit event về UI
- Partial: `StreamingAsrOrchestrator.maybeEmitPartial()` emit `RecognitionEvent.PartialResult`.
- Final: `flushFinalSegment()` emit `RecognitionEvent.FinalResult`.
- UI: `MainActivity.handleEvent(...)`:
    - partial -> `tvRealtime`,
    - final -> `tvFinal` và `displayWordTimestamps(...)`.

**Ý nghĩa**
- Tách biệt tầng inference và tầng presentation.
- UI chỉ consume event, không phụ thuộc chi tiết model.

## 5) Vòng đời model/session liên quan I/O
- `ModelPathResolver.resolveModelPaths()` copy model ONNX từ assets sang internal storage.
- `OnnxSessionManager.load(...)` tạo 3 session: encoder/decoder/joiner, cấu hình thread.
- `StreamingAsrOrchestrator.initialize(...)` khởi tạo inference engine theo trạng thái model load.

**Ý nghĩa**
- Đảm bảo model artifact khả dụng local trước khi suy luận.
- Quản lý tài nguyên ONNX tách riêng để dễ tái sử dụng/giải phóng.

## 6) Tóm tắt luồng end-to-end
1. User nói vào mic (hoặc sample file) -> `AudioFrame`.
2. Queue/backpressure -> preprocess -> VAD.
3. Speech frame -> segment + feature log-mel.
4. Feature -> encoder ONNX -> decoder/joiner beam search -> token ids.
5. Token ids -> text (+ timestamps) -> event.
6. UI nhận event và render realtime/final.

## 7) Ghi chú kỹ thuật
- `AudioPreprocessor.process()` hiện chưa biến đổi dữ liệu (passthrough), dù đã có attach AEC/NS/AGC.
- `TokenTimestampAligner` đang kiểm tra prefix word boundary sau khi decode từng token; vì `tokenizer.decode(...)` đã strip prefix, heuristic này có thể kém chính xác ở một số mô hình BPE.
