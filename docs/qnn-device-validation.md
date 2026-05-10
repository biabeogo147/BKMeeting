# QNN Device Validation Notes

This document records the preflight state before physical Android QNN HTP/NPU runtime validation starts.

## Current Preflight Status

| Area | Status |
| --- | --- |
| Zipformer QNN artifact | Packaged as `models/asr/zipformer/qnn_u16u8` with QDQ quantization metadata and fixed encoder shapes. |
| VPCD CPU artifact | Packaged as `models/punctuation/vpcd/vpcd_balanced/model.mobile.onnx`; byte-identical to Python `vpcd_balanced.onnx`. |
| VPCD CPU manifest | Declares QDQ quantization and QNN-readiness metadata with `fixed_shapes_ready = false`. |
| VPCD fixed-shape candidate | Staged as `models/punctuation/vpcd/qnn_fixed_1024x128`; Python QNN preflight passed. |
| Android QNN runtime | Provider-aware runtime config/session scaffolding is present. Real QNN execution still requires a custom QNN-enabled ONNX Runtime Android build and native QNN libraries. |
| Physical HTP proof | Not run yet. |

## Android Implementation Checkpoint

Completed in BKMeeting:

- runtime config is available on ASR and post-process config objects;
- `asr_config.json` can carry ASR and post-process runtime settings;
- `OnnxSessionManager` creates ASR sessions through provider-aware session options;
- `PunctuationOnnxSessionManager` creates the punctuation model session through provider-aware session options;
- AUTO mode recreates CPU sessions if QNN setup fails;
- strict mode sets `session.disable_cpu_ep_fallback = 1` for QNN-requested sessions;
- runtime diagnostics are logged by ASR and punctuation startup paths;
- VPCD fixed-shape candidate is selectable from `PunctuationModelCatalog`;
- Zipformer quantized instrumentation no longer requires exact FP32 transcript parity.

Verification last run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

All three commands passed locally after the runtime scaffolding and VPCD staging work.

Remaining hard gate:

- install a QNN-enabled ORT Android AAR and native QNN/HTP libraries;
- run strict HTP validation on physical Snapdragon hardware;
- collect benchmarks before promotion.

## Local Readiness Commands

Before any connected-device run, use:

```powershell
.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
```

The first command is non-blocking and prints the active ORT runtime source plus staged native library names. The second command must pass before a session should claim the repo is ready for custom QNN runtime validation.

## Instrumentation Entry Points

AUTO fallback validation on emulator/non-NPU hardware:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest --no-daemon
```

These tests default to expecting CPU fallback. If they are run later on a QNN-capable target while still using `AUTO`, allow a successful QNN selection explicitly:

```powershell
-Pandroid.testInstrumentationRunnerArguments.qnn.auto.allowQnn=true
```

Strict HTP validation on physical Snapdragon hardware:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true --no-daemon
```

The strict tests are guarded and skip unless `qnn.htp.required=true` is passed. When that flag is present, any missing `addQnn(...)` API, missing native library, unsupported backend, or graph coverage failure should fail the test loudly.

## Zipformer Quantized Acceptance Policy

`zipformer/qnn_u16u8` is allowed to drift from the FP32 transcript because it is a quantized runtime candidate. Exact FP32 transcript parity is not a blocker for QNN runtime wiring.

The runtime gate for Zipformer is now:

- the bundle loads through the manifest-backed Android path;
- decode does not return a `Decode error:`;
- transcript output is non-empty and manually acceptable for the validation sample;
- diagnostics clearly show whether QNN HTP or CPU fallback was selected;
- production promotion is decided only after physical-device strict HTP validation and benchmark results.

Keep `zipformer/fp32` as the CPU reference path. Use `zipformer/qnn_u16u8` as the QNN target even if Python `verify.model_bundle` reports small candidate-vs-reference transcript mismatches.

## VPCD Manifest State

`models/punctuation/vpcd/vpcd_balanced/bundle_manifest.json` now declares:

```json
"quantization": {
  "format": "QDQ",
  "activation_type": "quint16",
  "weight_type": "quint8",
  "preset": "sd8g2_balanced",
  "fixed_shapes": false
}
```

It also declares:

```json
"qnn_readiness": {
  "target_backend": "qnn_htp",
  "model_session_candidate": true,
  "tokenizer_policy": "cpu_only_first_slice",
  "requires_fixed_shapes": true,
  "fixed_shapes_ready": false
}
```

`fixed_shapes_ready = false` is intentional for the active Android CPU-safe namespace. The current active VPCD ONNX inputs remain symbolic:

- `input_ids`: `[batch, encoder_sequence]`
- `attention_mask`: `[batch, encoder_sequence]`
- `decoder_input_ids`: `[batch, decoder_sequence]`
- `decoder_attention_mask`: `[batch, decoder_sequence]`

The fixed-shape path has now been staged in Android as a sibling deploy candidate:

```text
modelassets/src/main/assets/models/punctuation/vpcd/qnn_fixed_1024x128/
  bundle_manifest.json
  model.mobile.onnx
  tokenizer.encode.onnx
  tokenizer.decode.onnx
  tokenizer.to_model_id_map.json
  tokenizer.from_model_id_map.json
  golden_samples.jsonl
  qnn_preflight_report.json
```

Candidate identity:

- model variant: `vpcd_balanced_fixed_1024x128`
- model SHA256: `3A54567924281D472C8B271E0D5FCCB59652DF0C05A7A6D9CC586E17AB9888CA`
- staged manifest SHA256: `C25783A685F48E2C5C83945A196D997C03978F09C9846A0B6B5B5E09A5D6A439`
- QNN preflight report SHA256: `33D8C15FEF86AFA12CE263B8BFE2DAF3276E9A6D7797F669B9E69CA1F7095A70`
- asset namespace: `models/punctuation/vpcd/qnn_fixed_1024x128`
- fixed inputs: `input_ids[1,1024]`, `attention_mask[1,1024]`, `decoder_input_ids[1,128]`, `decoder_attention_mask[1,128]`

Keep the current dynamic active bundle as the CPU fallback baseline. The staged fixed-shape namespace is the QNN target until a later promotion decision deliberately changes the production namespace.

## First Strict Validation Target

When QNN EP runtime packaging is ready:

- ASR: `zipformer/qnn_u16u8`, start with encoder on QNN HTP and decoder/joiner on CPU.
- VPCD: the fixed-shape `qnn_fixed_1024x128/model.mobile.onnx` candidate on QNN HTP.
- VPCD tokenizer graphs: keep `tokenizer.encode.onnx` and `tokenizer.decode.onnx` on CPU through ORT Extensions.
- Strict mode: disable ORT CPU fallback for any QNN-requested session.

Expected diagnostics should make the selected provider explicit:

```text
ASR_RUNTIME requested=QNN_HTP_STRICT selected=QNN_HTP component=encoder
PUNCT_RUNTIME requested=QNN_HTP_STRICT selected=QNN_HTP component=model
PUNCT_RUNTIME tokenizerProvider=CPU reason=first_slice_policy
```

Current implementation note:

- the runtime diagnostics object records `requested` and `selected` as execution modes such as `AUTO_QNN_HTP_THEN_CPU` or `QNN_HTP_STRICT`
- provider placement is captured separately in `encoder=...`, `decoder=...`, `joiner=...`, `punctuationModel=...`, and `tokenizer=...`
- for AUTO fallback runs on this repo snapshot, the important proof is `selected=CPU_ONLY` plus a non-empty `fallbackReason`
