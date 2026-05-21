# modelassets

`modelassets` is the install-time Play Asset Delivery pack that ships the ONNX models bundled inside the APK/AAB flow used by BKMeeting.

For the full cross-repo QNN/NPU path, including Python quantization and Android runtime packaging, see:

- `../docs/qnn/playbook.md`

## Active runtime contract

The Android app now uses one shared manifest-driven bundle contract. The `modelassets` pack ships:

- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/qnn_fixed_1024x128`
- `models/punctuation/vpcd/precompiled_qnn_onnx`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`
- `models/asr/zipformer/precompiled_qnn_onnx`

Each bundle is expected to contain:

- `bundle_manifest.json`
- runtime artifacts declared under `artifacts`
- optional test fixtures declared under `fixtures`

The shared Android runtime reads those bundles through `com.navis.bkacs.modelbundle`.

## Canonical namespaces

- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/qnn_fixed_1024x128`
- `models/punctuation/vpcd/precompiled_qnn_onnx`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`
- `models/asr/zipformer/precompiled_qnn_onnx`

Only the namespaces listed above are active in the current Android asset packs.

## Folder contents

### `models/punctuation/vpcd/vpcd_balanced`

Expected files:

- `bundle_manifest.json`
- `model.mobile.onnx`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`
- `golden_samples.jsonl`

Current status:

- `model.mobile.onnx` is the `vpcd_balanced` artifact exported from `python-model-test`
- verified 2026-05-09: SHA256 `DE0EF26794203385B6B5DCC3C65150C5B263A14E548F78F53A02F45B08FDCD37`, byte-identical to `python-model-test/assets/vietnamese-punc-cap-denorm-v1/onnx/vpcd_balanced.onnx`
- the ONNX graph is PTQ/QDQ: it contains `QuantizeLinear` / `DequantizeLinear` nodes and `UINT16` / `UINT8` initializers, matching `QUInt16` activations + `QUInt8` weights
- `bundle_manifest.json` declares `metadata.quantization` and `metadata.qnn_readiness`
- `metadata.quantization.fixed_shapes = false` is intentional for the active CPU-safe namespace because its ONNX inputs remain symbolic
- Python now produces a fixed-shape QNN candidate at `python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128`
- keep the fixed-shape candidate in the sibling namespace `models/punctuation/vpcd/qnn_fixed_1024x128`
- this is still executed by the current Android CPU session path until QNN EP runtime wiring and physical HTP validation are added

### `models/punctuation/vpcd/qnn_fixed_1024x128`

Expected files match `models/punctuation/vpcd/vpcd_balanced`, with `qnn_preflight_report.json` included for provenance.

Current status:

- staged 2026-05-10 from `python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128`
- `model.mobile.onnx` SHA256 is `3A54567924281D472C8B271E0D5FCCB59652DF0C05A7A6D9CC586E17AB9888CA`
- manifest `asset_namespace` is patched to this staged Android namespace
- metadata declares QDQ `QUInt16`/`QUInt8` quantization and fixed model inputs `[1,1024]` and `[1,128]`
- this namespace is selectable from `PunctuationModelCatalog`, but still falls back to CPU unless runtime config requests QNN and a QNN-capable ORT build is present

### `models/punctuation/vpcd/precompiled_qnn_onnx`

Expected files:

- `bundle_manifest.json`
- `model.mobile.onnx`
- `model.bin`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`
- `io_contract.json`
- `golden_samples.jsonl`

Current status:

- staged 2026-05-20 from `python-model-test/build/aihub/android_bundle/vpcd/20260519-6pm`
- `model.mobile.onnx` is the AI Hub compiled precompiled-ONNX artifact renamed into the stable Android model role
- `model.bin` is required external data and must stay beside `model.mobile.onnx`
- `io_contract.json` is packaged as an artifact and now drives Android-side `int64 -> int32` narrowing for model-session inputs
- tokenizer graphs remain CPU-side in this first slice
- this lane is packaged and selectable, but it is not the default punctuation path and it does not by itself prove Snapdragon HTP execution

### `models/asr/zipformer/fp32`

Expected files:

- `bundle_manifest.json`
- `encoder.onnx`
- `decoder.onnx`
- `joiner.onnx`
- `tokens.txt`
- `sample_manifest.jsonl`
- `expected_outputs.jsonl`

This is the default Android acoustic model path.

### `models/asr/zipformer/qnn_u16u8`

Expected files:

- `bundle_manifest.json`
- `encoder.onnx`
- `decoder.onnx`
- `joiner.onnx`
- `tokens.txt`
- `sample_manifest.jsonl`
- `expected_outputs.jsonl`

This is a staged bundle-backed option for future QNN/NPU work. It is packaged and selectable, but it is not the default Android runtime.

Its manifest currently declares a fixed encoder input shape. Android must pad encoder features to `metadata.fixed_encoder_frames` and still pass the true frame count in `x_lens`.

### `models/asr/zipformer/precompiled_qnn_onnx`

Expected files:

- `bundle_manifest.json`
- `encoder.onnx`
- `model.bin`
- `decoder.onnx`
- `joiner.onnx`
- `tokens.txt`
- `io_contract.json`
- `sample_manifest.jsonl`
- `expected_outputs.jsonl`

Current status:

- staged 2026-05-20 from `python-model-test/build/aihub/android_bundle/zipformer/20260519-6pm`
- `encoder.onnx` is the AI Hub compiled precompiled-ONNX artifact renamed into the stable Android encoder role
- `model.bin` is required external data and must stay beside `encoder.onnx`
- `io_contract.json` is packaged as an artifact and now drives Android-side `x_lens` narrowing from `int64` to `int32`
- decoder and joiner remain CPU-side in this first slice
- this lane is packaged and selectable, but it is not the default ASR runtime and it does not by itself prove Snapdragon HTP execution

## Export and sync from `python-model-test`

Run export, verify, and sync commands from the `python-model-test` repo root.

### Punctuation bundle

Export from `python-model-test`:

```bash
python -m tools.bundle_export \
  --project vpcd \
  --model-dir assets/vietnamese-punc-cap-denorm-v1 \
  --output-dir build/model_bundle/vpcd/vpcd_balanced \
  --asset-namespace models/punctuation/vpcd/vpcd_balanced \
  --model-variant vpcd_balanced
```

Verify:

```bash
python -m verify.model_bundle \
  --project vpcd \
  --model-dir assets/vietnamese-punc-cap-denorm-v1 \
  --bundle-dir build/model_bundle/vpcd/vpcd_balanced
```

Sync into Android:

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant vpcd_balanced \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

For the NPU deployment path, stage the fixed-shape candidate under its own namespace instead of overwriting the dynamic `vpcd_balanced` reference:

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant qnn_fixed_1024x128 \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

The sync command writes this candidate into `modelassets` and patches the staged manifest `asset_namespace` to `models/punctuation/vpcd/qnn_fixed_1024x128`. The fixed candidate has model SHA256 `3A54567924281D472C8B271E0D5FCCB59652DF0C05A7A6D9CC586E17AB9888CA`, QDQ `QUInt16`/`QUInt8` quantization, and fixed model inputs `[1,1024]` and `[1,128]` for encoder and decoder sequences.

### Zipformer FP32 bundle

Export from `python-model-test`:

```bash
python -m tools.bundle_export \
  --project zipformer \
  --model-dir assets/zipformer \
  --output-dir build/model_bundle/zipformer/fp32 \
  --asset-namespace models/asr/zipformer/fp32 \
  --model-variant fp32
```

Verify:

```bash
python -m verify.model_bundle \
  --project zipformer \
  --model-dir assets/zipformer \
  --bundle-dir build/model_bundle/zipformer/fp32
```

Sync into Android:

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant fp32 \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

### Zipformer QNN bundle

After the Python quantize/export flow produces `build/model_bundle/zipformer/qnn_u16u8`, sync the bundle files into Android:

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant qnn_u16u8 \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

### AI Hub precompiled ONNX bundles

First synthesize Android-ready bundles from the Step 5 deployment packages:

```bash
python -m aihub.android_bundle \
  --project all \
  --run-label 20260519-6pm \
  --repo-root . \
  --device-name "Samsung Galaxy S24 (Family)" \
  --qairt-version 2.46.0 \
  --overwrite
```

Then sync them into BKMeeting:

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant precompiled_qnn_onnx \
  --source-bundle build/aihub/android_bundle/zipformer/20260519-6pm \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant precompiled_qnn_onnx \
  --source-bundle build/aihub/android_bundle/vpcd/20260519-6pm \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

## Build and verification

Run from `bkmeeting`:

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

```bash
./gradlew :app:connectedDebugAndroidTest --no-daemon
```

```bash
./gradlew :app:assembleDebug --no-daemon
```

```bash
./gradlew :app:bundleDebug --no-daemon
```

## Notes

- Local debug tasks mirror `modelassets/src/main/assets` into the base debug APK so IDE and emulator runs can load the same `models/...` paths without bundletool.
- `:app:assembleDebug`, `:app:installDebug`, and debug instrumentation tasks now avoid attaching the `:modelassets` asset pack entirely; local runs should install the base debug APK rather than extracted bundle splits.
- This guard exists because the generated `modelassets-master.apk` can exceed 2 GiB and trigger `INSTALL_PARSE_FAILED_NO_CERTIFICATES` with `APK Signature Scheme v3: integer overflow` during local split installs.
- Bundle tasks keep those files in the install-time asset pack only.
- If a bundle namespace changes in Python, update the Android config/catalog and `tools.sync_android_bundle` mapping before syncing into BKMeeting.
- The precompiled AI Hub lane must always ship `model.bin` and `io_contract.json` beside the compiled ONNX file.
