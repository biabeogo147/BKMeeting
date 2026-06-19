# modelassets

`modelassets/` is the Android install-time asset-pack source for the live `BKMeeting` model surface.

## Live bundles

Only these four bundle namespaces are kept in the shipped Android package:

- `models/asr/zipformer/fp32`
- `models/asr/zipformer/precompiled_qnn_onnx`
- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/precompiled_qnn_onnx`

The retained QNN candidate namespaces were intentionally removed from the live Android package.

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

The Android repo consumes bundles produced by the sibling `python-model-test` workspace.

Maintained sync targets:

- Zipformer FP32 baseline
- Zipformer AI Hub precompiled lane
- VPCD CPU baseline
- VPCD AI Hub precompiled lane

## Typical sync commands

Run from `python-model-test/`.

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

The precompiled AI Hub bundles are the maintained Android NPU lanes.

Important artifacts:

- compiled ONNX model
- adjacent `model.bin` external data when present
- `io_contract.json` for Android-side input handling

## Read next

- `README.md`
- `docs/architecture/overview.md`
- `docs/qnn/playbook.md`
