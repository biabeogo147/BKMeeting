# ASR config file

Ung dung doc file `app/src/main/assets/asr_config.json` ngay khi khoi dong `MainActivity`.
Khong con buoc bam `Init` thu cong trong UI. Engine ASR duoc tao san va se duoc tao lai khi nguoi dung doi ASR model trong spinner.

## Cấu trúc tối thiểu

```json
{
  "pipeline": {
    "enableVad": true
  }
}
```

## Các key đang hỗ trợ

- `pipeline.enableVad`: bat/tat VAD trong orchestrator.
- `vad.silenceDurationMs`, `vad.speechDurationMs`: nguong VAD.
- `inference.*`: giu nguyen y nghia nhu `RecognizerConfig.InferenceConfig`.
- `postProcess.enabled`: bat/tat tang post-process sau decoder.
- `postProcess.windowTokenCount`: so token duoi duoc dua vao post-process runtime.

## Luu y theo codebase hien tai

- ASR model duoc chon tu `com.navis.bkacs.asr.catalog.AsrModelCatalog`.
- Punctuation model duoc chon tu `com.navis.bkacs.postprocess.catalog.PunctuationModelCatalog`.
- `postProcess.model` khong doc tu `asr_config.json`. Model punctuation duoc chon tu dropdown UI.
- `postProcess.enabled` va `postProcess.windowTokenCount` van duoc nap tu `asr_config.json`.
- Punctuation runtime hien tai la placeholder:
  - `assets://...` se di qua `AssetBackedPunctuationRuntime`
  - neu khong phai asset-backed thi se di qua `PassthroughPunctuationProcessor`
  - chua co inference model that cho punctuation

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
  },
  "postProcess": {
    "enabled": true,
    "windowTokenCount": 24
  }
}
```
