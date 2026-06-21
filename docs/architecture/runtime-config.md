# Runtime Config

This document describes the runtime-facing config surface used by `BKMeeting`.

## Where config comes from

`AsrViewModel` loads session config through:

- `com.navis.bkacs.asr.api.AsrConfigLoader`

It attempts to read:

- `asr_config.json`

from app assets. If the file is missing or invalid, the app falls back to built-in defaults from `RecognitionSessionConfig`, `AsrConfig`, `PostProcessConfig`, and `RuntimeConfig`.

That means a fresh clone can still run without a checked-in `asr_config.json`.

## JSON sections currently supported

`AsrConfigLoader` reads these top-level sections:

- `ui`
- `pipeline`
- `vad`
- `inference`
- `runtime`
- `postProcess`

Inside `postProcess`, it also reads:

- `runtime`

Model selection does not currently come from JSON. The app selects active ASR and punctuation bundles through the Android model catalogs.

UI surface selection does come from JSON:

- `ui.liveControlsEnabled`
  - `true` keeps the live `Start` / `Stop` controls visible
  - `false` ships the sample-only surface

## Defaults

### ASR defaults

From `AsrConfig`:

- audio
  - `sampleRate = 16000`
  - `channels = 1`
  - `chunkMs = 20`
- preprocess
  - `enableAec = false`
  - `enableNs = false`
  - `enableAgc = false`
- pipeline
  - `enableVad = true`
- VAD
  - `silenceDurationMs = 300`
  - `speechDurationMs = 50`
- inference
  - `enableTokenTimestamps = true`
  - `emitPartialIntervalMs = 200`
  - `maxBufferedChunks = 80`
  - `intraOpThreads = 2`
  - `interOpThreads = 1`
- model
  - `modelName = "zipformer/fp32"`
  - `assetsBundleDir = "models/asr/zipformer/fp32"`

### Post-process defaults

From `PostProcessConfig`:

- `enabled = true`
- `windowTokenCount = 24`
- model
  - `modelName = "tourmii/vietnamese-punc-cap-denorm-v1"`
  - `assetsBundleDir = "models/punctuation/vpcd/vpcd_balanced"`
  - note: this shipped default is the quantized punctuation lane; the live catalog also exposes `models/punctuation/vpcd/fp32`

### Runtime defaults

From `RuntimeConfig`:

- `executionMode = CPU_ONLY`
- `qnnBackendType = "htp"`
- `htpPerformanceMode = "balanced"`
- `enableProfiling = false`

### UI defaults

From `RecognitionSessionConfig.UiConfig`:

- `liveControlsEnabled = true`

Shipped asset override in `app/src/main/baseassets/asr_config.json`:

- `liveControlsEnabled = false`

## Execution modes

The runtime currently understands these values for `executionMode`:

- `CPU_ONLY`
- `AUTO_QNN_HTP_THEN_CPU`
- `QNN_HTP_STRICT`
- `QNN_CPU_TEST`

Behavior summary:

- `CPU_ONLY`
  - current safe default
- `AUTO_QNN_HTP_THEN_CPU`
  - attempt the requested QNN placement, then fall back to CPU if session creation fails
- `QNN_HTP_STRICT`
  - validation mode; disable ORT CPU fallback for requested QNN sessions
- `QNN_CPU_TEST`
  - smoke mode for QNN provider registration, not real acceleration

## Example config

```json
{
  "ui": {
    "liveControlsEnabled": false
  },
  "pipeline": {
    "enableVad": true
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
  "runtime": {
    "executionMode": "CPU_ONLY",
    "qnnBackendType": "htp",
    "htpPerformanceMode": "balanced",
    "enableProfiling": false
  },
  "postProcess": {
    "enabled": true,
    "windowTokenCount": 24,
    "runtime": {
      "executionMode": "CPU_ONLY",
      "qnnBackendType": "htp",
      "htpPerformanceMode": "balanced",
      "enableProfiling": false
    }
  }
}
```

## What JSON does not control today

The JSON loader does not currently switch bundle namespaces directly.

These still come from the Android catalogs and app wiring:

- active ASR bundle namespace
- active punctuation bundle namespace

That keeps model inventory and app-visible choices aligned with what is actually packaged under `modelassets/`.

Current lane defaults still come from the Android catalogs:

- CPU / emulator -> `Zipformer (CPU)` + `VPCD (Quantized)`
- packaged Snapdragon -> `Zipformer (NPU)` + `VPCD (Quantized)`

## Practical guidance

- Use `CPU_ONLY` as the default developer mode.
- Use `AUTO_QNN_HTP_THEN_CPU` only on a packaged QNN-capable surface when you want to exercise fallback behavior.
- Use `QNN_HTP_STRICT` only on a real Snapdragon validation target.
- Keep `ui.liveControlsEnabled = false` in the shipped config unless you intentionally want to expose live capture controls.
- Keep tokenizer graphs on CPU in the retained punctuation QNN validation slice.

## Read next

- `docs/architecture/testing.md`
- `docs/qnn/playbook.md`
