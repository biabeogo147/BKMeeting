# ASR Unit Test Plan (Junit4 + Mockito) cho BKMeeting

Tài liệu này chuyển đổi kế hoạch test của bạn thành checklist triển khai cụ thể theo codebase hiện tại, ưu tiên test nhanh, tách lớp, tránh phụ thuộc model ONNX thật trong unit test JVM.

## 0) Mục tiêu & nguyên tắc

- Bao phủ các lớp chính: `audio` → `vad` → `model/decoder/tokenizer` → `pipeline` → `api/config`.
- Ưu tiên unit test chạy trong `app/src/test` (JVM), dùng mock cho dependency nặng.
- Chỉ đưa test cần Android runtime vào `app/src/androidTest`.
- Không load model ONNX thật trong unit test.

## 1) Hiện trạng test trong repo

Đang có:
- `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceEngineJavaTest.java`
- `app/src/test/java/com/navis/bkacs/asr/model/ModelPathResolverJavaTest.java`
- `app/src/test/java/com/navis/bkacs/asr/vad/SegmentAssemblerJavaTest.java`
- `app/src/test/java/com/navis/bkacs/ExampleUnitTest.java`
- `app/src/androidTest/java/com/navis/bkacs/ExampleInstrumentedTest.java`

### Lưu ý quan trọng cần sửa trước khi mở rộng test
- `StreamingInferenceEngineJavaTest` hiện dùng constructor không còn đúng signature.
- Cần đổi test này sang mock theo constructor hiện tại hoặc tạm tắt để không chặn CI.

## 2) Phạm vi test đề xuất (điều chỉnh theo code hiện tại)

## A. Audio Layer (`asr.audio`)

### A1. `LogMelFeatureExtractorTest` (JVM)
- `extract_returns80MelBins`: mọi frame output có đúng 80 bins.
- `extract_streamingContinuity_usesCachedSamples`: gọi `extract` nhiều chunk liên tiếp không mất continuity.
- `extract_shortInput_returnsEmptyAndCaches`: input ngắn hơn cửa sổ thì chưa ra frame và cache đúng.
- `reset_clearsStreamingState`: sau `reset()`, trạng thái streaming không bị “dính” chunk cũ.

### A2. `AudioPreprocessorTest`
- `process_passThrough`: `process(frame)` trả lại đúng frame input.
- `release_safeWhenNeverAttached`: gọi `release()` khi chưa `attach()` không crash.
- Các case AEC/NS/AGC nên để **androidTest/Robolectric**, vì dùng API `android.media.audiofx`.

### A3. `AudioFrameTest` (JVM)
- `constructor_setsAllFields`.
- `fields_areFinal` (assert hành vi bất biến ở mức object contract).

## B. VAD Layer (`asr.vad`)

### B1. `WebRtcVadProcessorTest`
- Vì `VadWebRTC` được tạo trực tiếp trong constructor, unit mock thuần khó tách.
- Có 2 hướng:
    1. Refactor nhẹ để inject adapter/interface VAD (khuyến nghị).
    2. Giữ nguyên code và test mức cao hơn ở orchestrator.

Nếu refactor được, thêm các case:
- `speech_returnsSPEECH`.
- `firstNonSpeechAfterSpeech_returnsEND_OF_SEGMENT`.
- `nonSpeechWithoutPriorSpeech_returnsNON_SPEECH`.
- `close_delegatesToVad`.

### B2. `SegmentAssemblerTest` (JVM)
- `appendAndSnapshotKeepOrder` (đã có).
- `clearEmptiesData` (đã có).
- `snapshot_isUnmodifiable`: sửa expectation cho đúng hành vi `Collections.unmodifiableList`.
- `append_manyFrames_noFailure`: append 1000+ frame.

## C. Model Layer (`asr.model`)

### C1. `OnnxModelInspectorTest` (mock-based)
- Mock `OrtSession` metadata để verify parse tên input/output.
- Test nhánh thiếu node/output trả lỗi rõ ràng.

### C2. `OnnxSessionManagerTest` (mock-based)
- `load_createsThreeSessions`.
- `load_appliesThreadConfig`.
- `isLoaded_trueWhenAllReady`.
- `close_closesAllAndNulls`.

> Gợi ý: tách factory tạo `OrtEnvironment`/`OrtSession` để mock dễ hơn thay vì mock static nặng.

### C3. `StreamingInferenceEngineTest`
- Sửa test hiện có theo constructor mới.
- Nhóm case nên có:
    - `acceptAudioChunk_buffersSamples`.
    - `decodePartial_returnsModelNotReady_whenModelUnavailable`.
    - `finalizeSegment_returnsModelNotReady_whenModelUnavailable`.
    - `resetSegment_clearsBuffers`.
- Các case decode thực (token/timestamp) nên mock decoder/tokenizer hoặc để integration test.

## D. Decoder Layer (`asr.decoder`)

### D1. `BeamSearchTransducerDecoderTest` (mock-based)
- `encodeFeatures_flattensAndRunsEncoder`.
- `decodeStep_advancesTimeStep`.
- `blankToken_keepsBeamAndAdvances`.
- `nonBlank_expandsHypothesis`.
- `getPartialResult_returnsBestBeam`.
- `finalizeDecode_returnsBestBeam`.
- `reset_clearsState`.

### D2. `TokenTimestampAlignerTest` (JVM)
- `emptyInput_returnsEmpty`.
- `singleWord_mapsCorrectTimeMs`.
- `multipleWords_mapsBoundaries`.
- `blankToken_filteredOut`.
- `timeConversion_uses10msFrameShift`.

## E. Tokenizer Layer (`asr.tokenizer`)

### `BpeTokenizerTest` (JVM)
- `loadFromAssets_parsesTokensByLineOrder` (có thể dùng fake asset loader hoặc helper constructor).
- `decode_skipsBlankAndUnk`.
- `decode_handlesWordStartPrefix_UnderscoreBar` (ký tự `▁`).
- `decode_handlesContinuationPrefix_HashHash` (`##`).
- `decode_emptyInput_returnsEmptyString`.

> Lưu ý: hiện tại `decode()` **không** xử lý prefix `_` riêng; không nên viết test yêu cầu `_` trừ khi bạn chủ động đổi implementation.

## F. Orchestrator Layer (`asr.pipeline`)

### `StreamingAsrOrchestratorTest` (heavy mocking)
- `initialize_createsPipelineComponents`.
- `start_emitsRunningState`.
- `stop_flushesFinalAndEmitsStopped`.
- `release_releasesResources`.
- `speechPath_appendsSegmentAndFeedsInference`.
- `endOfSegment_emitsFinalAndClearsSegment`.
- `nonSpeech_doesNotAppendSegment`.
- `partialEmission_respectsEmitInterval`.
- `backpressure_dropOldest_dropsHeadWhenFull`.

> Để test sâu hơn, nên refactor nhỏ để inject dependency (microphone/vad/inference/clock/executor) thay vì khởi tạo cứng trong `initialize()`.

### `AsrEngineFactoryTest`
- `create_returnsStreamingAsrOrchestrator`.

## G. API/Config Layer (`asr.api`)

### `RecognizerConfigTest` (JVM)
- `defaults_areExpected`.
- `customValues_preserved`.

### `RecognitionEventTest` (JVM)
- `stateChanged_carriesState`.
- `partialResult_carriesTextAndWords`.
- `finalResult_carriesTextAndWords`.
- `error_carriesCodeMessageCause`.

## 3) Test Utilities cần bổ sung

- `AudioFrameGenerator` (tạo frame chuẩn 16k/20ms, speech/silence pattern).
- `FakeDecoderResultBuilder` (dữ liệu token/timeStep mẫu).
- `FakeTokenizerData` (vocab nhỏ cho test).
- `TestClock` cho kiểm soát thời gian partial emit.

## 4) Lộ trình triển khai đề xuất

### Phase 1 (Nhanh, ít phụ thuộc Android/ONNX)
1. Sửa `StreamingInferenceEngineJavaTest` bị lệch constructor.
2. Hoàn thiện `SegmentAssemblerTest`.
3. Viết `BpeTokenizerTest`, `TokenTimestampAlignerTest`, `RecognizerConfigTest`, `RecognitionEventTest`.

### Phase 2 (Core logic decoder/model)
4. `BeamSearchTransducerDecoderTest` với mock session.
5. `OnnxSessionManagerTest`, `OnnxModelInspectorTest`.

### Phase 3 (Orchestrator)
6. Refactor nhỏ để tăng testability của `StreamingAsrOrchestrator`.
7. Viết orchestrator unit test theo flow + backpressure.

### Phase 4 (Android-specific)
8. `AudioPreprocessor` attach/release effects chuyển qua androidTest/Robolectric.
9. Bổ sung integration smoke test tối thiểu cho luồng từ frame -> event.

## 5) Định nghĩa hoàn thành (DoD)

- Tất cả test JVM chạy pass ổn định, không phụ thuộc model ONNX thật.
- Không còn test lỗi thời do sai constructor/signature.
- Mỗi module chính có test cho happy path + edge case.
- CI có task chạy riêng `test` (JVM) và `connectedAndroidTest`/Robolectric (nếu bật).

---

## Appendix: mapping nhanh “Plan gốc” -> “Plan triển khai”

- Bạn giữ nguyên tinh thần comprehensive là rất tốt.
- Các điểm mình tinh chỉnh để khả thi hơn:
    - Tách rõ JVM test vs Android runtime test.
    - Điều chỉnh 1 số expectation theo behavior hiện tại (`SegmentAssembler.snapshot`, `BpeTokenizer` không có `_` prefix logic).
    - Ưu tiên sửa test đang fail do constructor mismatch trước.
