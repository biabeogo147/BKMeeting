# Architecture Overview

This document describes the maintained Android runtime shape of `BKMeeting`.

## Repo ownership

`BKMeeting` owns:

- Android UI and session orchestration
- manifest-driven bundle loading
- provider-aware CPU / QNN runtime wiring
- official Android QNN packaging and device validation

`quantized-viet-asr-model` remains the source of truth for:

- model export
- quantization
- AI Hub precompiled bundle synthesis
- host-side bundle verification

## Canonical bundle namespaces

The Android package currently stages these namespaces:

- `models/asr/zipformer/fp32`
- `models/asr/zipformer/precompiled_qnn_onnx`
- `models/punctuation/vpcd/fp32`
- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/precompiled_qnn_onnx`

The live selector surface maps to:

- `Zipformer (CPU)`
- `Zipformer (NPU)`
- `VPCD (Quantized)`
- `VPCD (FP32)`

Retained validation-only punctuation bundle:

- `models/punctuation/vpcd/precompiled_qnn_onnx`
  - kept for strict / lab validation, not exposed on the default live selector surface

## Runtime flow

1. `MainActivity` binds controls and renders transcript state.
2. `AsrViewModel` owns lane selection, sample selection, and engine lifecycle.
3. `StreamingAsrOrchestrator` runs audio ingest, VAD, inference, and final promotion.
4. `StreamingInferenceEngine` runs Zipformer encoder / decoder / joiner.
5. `PunctuationRuntime` promotes raw final text into punctuated text when enabled.

## UI contract

The screen is split into:

- `Session Controls`
- `Transcript Outputs`
- `Token timestamps`

Shipped default UI mode:

- sample-only surface via `ui.liveControlsEnabled = false`
- live `Start` / `Stop` controls remain in code but are hidden unless config re-enables them

Transcript state is intentionally separate:

- `realtimeText` -> realtime partial transcript
- `rawFinalText` -> raw post-ASR transcript before punctuation
- `finalText` -> punctuated / cased output

## Realtime sample semantics

`Test Sample` no longer fast-feeds decoded audio.

Current behavior:

- the ASR bundle supplies sample metadata through `sample_manifest.jsonl`
- the UI stores the selected sample in ViewModel state
- sample chunks carry audio-relative offsets
- chunks are released only when their wall-clock playback time arrives
- `AudioFrame.captureTimeMs` is set from the scheduled playback point
- raw final and punctuated final are held until playback has reached sample end

This keeps partial throttling and perf diagnostics aligned with realtime behavior.

## Provider policy

Supported execution modes remain:

- `CPU_ONLY`
- `AUTO_QNN_HTP_THEN_CPU`
- `QNN_HTP_STRICT`
- `QNN_CPU_TEST`

Live lane intent:

- CPU surfaces default to the FP32 ASR + quantized VPCD pair
- packaged Snapdragon surfaces default to precompiled Zipformer ASR + quantized VPCD
- diagnostics log requested mode, selected mode, providers, and fallback reason

Precompiled placement today:

- Zipformer precompiled lane
  - encoder may run on QNN HTP
  - decoder and joiner may stay on CPU depending on manifest metadata
- VPCD precompiled lane
  - model session may run on QNN HTP
  - tokenizer graphs remain CPU-side

## Delivery model

`modelassets/` is the install-time asset-pack source.

Developer behavior:

- debug APKs mirror `modelassets/src/main/assets` into the base APK for local runs
- bundle flows keep the same namespaces while delivering through the asset-pack path
- `qnnOfficialArm64` release delivery is bundle-based only:
  - build `:app:bundleQnnOfficialArm64Release`
  - treat `AAB -> split/APKS install` as the maintained offline delivery path
  - do not expect a single tappable `.apk` under `app/build/outputs/apk/qnnOfficialArm64/release/`

The runtime always resolves bundles through the same `models/...` namespace contract.

Why the single-APK path is intentionally unsupported:

- `modelassets/` is an install-time asset pack, not a base-APK payload
- the unchanged offline `qnnOfficialArm64` model surface is too large for a normal monolithic APK workflow

## Verification posture

The maintained verification set covers:

- unit tests for bundle loading, provider assignment, UI state, and realtime perf math
- emulator-safe smoke for the CPU lane and new transcript UI shape
- strict Snapdragon validation for precompiled ASR and precompiled VPCD
- app-level smoke on the official QNN Android surface with precompiled ASR + CPU punctuation

## Read next

- `docs/architecture/runtime-config.md`
- `docs/architecture/testing.md`
- `docs/qnn/playbook.md`
