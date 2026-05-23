# Architecture Overview

This document describes the current Android runtime shape of `BKMeeting`.

For a top-level docs index, start with `docs/README.md`.

## What this repo owns

`BKMeeting` is the Android workspace for:

- streaming ASR
- punctuation, capitalization, and denormalization post-processing
- manifest-driven model loading from shared Python-exported bundles
- provider-aware runtime selection for CPU, QNN fallback, and strict QNN validation

The Python repo `python-model-test` remains the source of truth for model export, quantization, fixed-shape preparation, and bundle verification.

## Repo map

```text
BKMeeting/
  app/                    Android application module
  modelassets/            install-time asset pack with model bundles
  docs/                   canonical docs and historical plans
  tools/qnn/              helper scripts for ORT/QNN packaging
```

## Canonical model namespaces

The app currently uses these bundle namespaces:

- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`
- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/qnn_fixed_1024x128`

The CPU-safe baselines are:

- `models/asr/zipformer/fp32`
- `models/punctuation/vpcd/vpcd_balanced`

The current QNN candidates are:

- `models/asr/zipformer/qnn_u16u8`
- `models/punctuation/vpcd/qnn_fixed_1024x128`

## Shared bundle contract

The Android app and the Python repo now meet on one shared contract:

1. `python-model-test` exports a bundle with `bundle_manifest.json`
2. `modelassets/` packages that bundle under `models/...`
3. Android resolves the bundle through the shared `modelbundle` layer
4. runtime files are copied into app-local storage under `filesDir/<namespace>`
5. ONNX Runtime opens those staged local files

This shared flow is used by both ASR and punctuation.

## Android runtime pipeline

At a high level, the runtime flow is:

1. `MainActivity` collects user actions and observes UI state
2. `AsrViewModel` owns session orchestration and model selection
3. `StreamingAsrOrchestrator` owns the recognition pipeline
4. audio moves through queueing, optional preprocess, VAD, and feature extraction
5. `StreamingInferenceEngine` runs Zipformer encoder, decoder, and joiner
6. `PunctuationRuntime` runs the punctuation stage on decoded text
7. diagnostics report the requested execution mode, selected execution mode, component providers, and fallback reason when applicable

## Runtime provider policy

The runtime supports these execution modes:

- `CPU_ONLY`
- `AUTO_QNN_HTP_THEN_CPU`
- `QNN_HTP_STRICT`
- `QNN_CPU_TEST`

Provider placement is intentionally component-level:

- Zipformer `qnn_u16u8`
  - first QNN target: encoder
  - CPU in the first slice: decoder and joiner
- VPCD `qnn_fixed_1024x128`
  - first QNN target: `model.mobile.onnx`
  - CPU in the first slice: tokenizer encode and decode graphs
- VPCD `vpcd_balanced`
  - CPU only, because it remains the dynamic-shape baseline

`AUTO_QNN_HTP_THEN_CPU` tries QNN only where the selected bundle and policy allow it, then recreates CPU sessions if QNN setup fails.

`QNN_HTP_STRICT` is validation-only. It must fail loudly when the requested QNN placement cannot be created.

## Fixed-shape handling

The QNN candidates rely on fixed-shape metadata from the bundle manifest.

### Zipformer

For `models/asr/zipformer/qnn_u16u8`, Android reads:

- `metadata.fixed_encoder_frames`

or the equivalent:

- `metadata.fixed_input_shapes.encoder.x[1]`

The runtime pads encoder features to that fixed frame count while still passing the real frame count through `x_lens`.

### VPCD

For `models/punctuation/vpcd/qnn_fixed_1024x128`, the bundle carries fixed input sizes for the model session. Tokenizer graphs remain separate and stay on CPU in the first QNN slice.

## Delivery behavior

`modelassets/` is an install-time Play Asset Delivery pack.

Two developer flows matter:

- debug APK builds mirror `modelassets/src/main/assets` into the base APK
- bundle builds keep model files in the install-time asset pack path

The runtime code stays stable because the app always resolves models through the same `models/...` namespaces.

## Current verification posture

The repo already has:

- unit tests for shared bundle loading and runtime config
- instrumentation tests for punctuation tokenizer parity and bundle parity
- instrumentation tests for ASR bundle parity
- AUTO fallback tests for ASR and VPCD
- strict QNN device tests for ASR and VPCD

The official Android QNN lane has already been proven on a Snapdragon 8 Gen 2 target through strict precompiled device tests and real app smoke. Emulator-only work remains useful for shared app logic and UI contracts, but it does not replace physical-device HTP proof.

## Read next

- `docs/architecture/runtime-config.md`
- `docs/architecture/testing.md`
- `docs/qnn/playbook.md`
