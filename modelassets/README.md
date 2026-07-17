# modelassets

`modelassets/` is the Android install-time asset-pack source for the live `BKMeeting` model surface.

That delivery shape matters for release packaging:

- `qnnOfficialArm64` release is built as `:app:bundleQnnOfficialArm64Release`
- the maintained offline deliverable is a split package derived from the AAB
- a strict single local `.apk` is intentionally not supported for the unchanged shipped surface

## Live bundles

The shipped Android package currently keeps these namespaces staged:

- `models/asr/zipformer/fp32`
- `models/asr/zipformer/precompiled_qnn_onnx`
- `models/punctuation/vpcd/fp32`
- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/precompiled_qnn_onnx`

Live selector surface:

- `Zipformer (CPU)`
- `Zipformer (NPU)`
- `VPCD (Quantized)`
- `VPCD (FP32)`

Retained validation-only bundle:

- `models/punctuation/vpcd/precompiled_qnn_onnx`
  - kept for strict / lab validation, not exposed as the default live punctuation selector

The older QNN candidate namespaces were intentionally removed from the Android package.

## Bundle contract

Each bundle is expected to carry:

- `bundle_manifest.json`
- model artifacts declared by the manifest
- bundle fixtures used by Android tests

Current fixtures:

- ASR bundles
  - `sample_manifest.jsonl`
  - `expected_outputs.jsonl`
- punctuation bundles
  - `golden_samples.jsonl`

## Current sync sources

The Android repo consumes bundles produced by the sibling `quantized-viet-asr-model` workspace.

Maintained sync targets:

- Zipformer FP32 baseline
- Zipformer AI Hub precompiled lane
- VPCD quantized baseline
- VPCD FP32 baseline
- VPCD AI Hub precompiled lane for retained strict validation

## Typical sync commands

Run from `quantized-viet-asr-model/`.

### Zipformer FP32

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant fp32 \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

### Zipformer precompiled QNN

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant precompiled_qnn_onnx \
  --source-bundle build/aihub/android_bundle/zipformer/<run-label> \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

### VPCD CPU baseline

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant vpcd_balanced \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

### VPCD precompiled QNN

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant precompiled_qnn_onnx \
  --source-bundle build/aihub/android_bundle/vpcd/<run-label> \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

## Notes on precompiled bundles

The Zipformer precompiled AI Hub bundle is the maintained live ASR NPU lane.
The VPCD precompiled AI Hub bundle remains staged for retained validation and future re-enable work.

Important artifacts:

- compiled ONNX model
- adjacent `model.bin` external data when present
- `io_contract.json` for Android-side input handling

## Read next

- `README.md`
- `docs/architecture/overview.md`
- `docs/qnn/playbook.md`
