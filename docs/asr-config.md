# ASR config file

Ứng dụng hỗ trợ đọc file `app/src/main/assets/asr_config.json` khi nhấn **Init** trong UI.

## Cấu trúc tối thiểu

```json
{
  "pipeline": {
    "enableVad": true
  }
}
```

## Các key đang hỗ trợ

- `pipeline.enableVad`: bật/tắt VAD trong orchestrator.
  - `true`: chạy VAD, chỉ đẩy speech vào model, tự động chốt câu khi gặp `END_OF_SEGMENT`.
  - `false`: bỏ qua VAD, mọi frame đi thẳng vào inference cho tới khi người dùng bấm stop.
- `vad.silenceDurationMs`, `vad.speechDurationMs`: ngưỡng VAD.
- `inference.*`: giữ nguyên ý nghĩa như `RecognizerConfig.InferenceConfig`.

## Lưu ý pipeline

- Log-mel frontend luôn được bật trong `StreamingInferenceEngine`.
- Biến cấu hình pipeline hiện chỉ còn `enableVad`.

## Ví dụ đầy đủ

```json
{
  "pipeline": {
    "enableVad": false
  },
  "vad": {
    "silenceDurationMs": 500,
    "speechDurationMs": 120
  },
  "inference": {
    "enableTokenTimestamps": true,
    "emitPartialIntervalMs": 200,
    "maxBufferedChunks": 120,
    "intraOpThreads": 2,
    "interOpThreads": 1
  }
}
```
