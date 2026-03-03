# ASR config file

Ứng dụng hỗ trợ đọc file `app/src/main/assets/asr_config.json` khi nhấn **Init** trong UI.

## Cấu trúc tối thiểu

```json
{
  "pipeline": {
    "enableVad": true,
    "enableLogMel": true
  }
}
```

## Các key đang hỗ trợ

- `pipeline.enableVad`: bật/tắt VAD trong orchestrator.
  - `true`: chạy VAD, chỉ đẩy speech vào model, tự động chốt câu khi gặp `END_OF_SEGMENT`.
  - `false`: bỏ qua VAD, mọi frame đi thẳng vào inference cho tới khi người dùng bấm stop.
- `pipeline.enableLogMel`: bật/tắt frontend log-mel trong `StreamingInferenceEngine`.
  - `true`: dùng `LogMelFeatureExtractor` như pipeline hiện tại.
  - `false`: tạm thời trả về thông báo model hiện tại cần acoustic features (chưa có raw-waveform frontend).
- `vad.silenceDurationMs`, `vad.speechDurationMs`: ngưỡng VAD.
- `inference.*`: giữ nguyên ý nghĩa như `RecognizerConfig.InferenceConfig`.

## Ví dụ đầy đủ

```json
{
  "pipeline": {
    "enableVad": false,
    "enableLogMel": true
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
