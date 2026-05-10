# modelassets

`modelassets` is the install-time Play Asset Delivery pack that ships the ONNX models bundled inside the APK/AAB flow used by BKMeeting.

For the full cross-repo QNN/NPU path, including Python quantization and Android runtime packaging, see:

- `../docs/qnn/playbook.md`

## Active runtime contract

The Android app now uses one shared manifest-driven bundle contract. The `modelassets` pack ships:

- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/qnn_fixed_1024x128`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`

Each bundle is expected to contain:

- `bundle_manifest.json`
- runtime artifacts declared under `artifacts`
- optional test fixtures declared under `fixtures`

The shared Android runtime reads those bundles through `com.navis.bkacs.modelbundle`.

## Canonical namespaces

- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/qnn_fixed_1024x128`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`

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

## Export and sync from `python-model-test`

Run export, verify, and sync commands from the `python-model-test` repo root.

### Punctuation bundle

Export from `python-model-test`:

```bash
python -m src.export.model_bundle \
  --project vpcd \
  --model-dir assets/vietnamese-punc-cap-denorm-v1 \
  --output-dir build/model_bundle/vpcd/vpcd_balanced \
  --asset-namespace models/punctuation/vpcd/vpcd_balanced \
  --model-variant vpcd_balanced
```

Verify:

```bash
python -m src.verify.model_bundle \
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
python -m src.export.model_bundle \
  --project zipformer \
  --model-dir assets/zipformer \
  --output-dir build/model_bundle/zipformer/fp32 \
  --asset-namespace models/asr/zipformer/fp32 \
  --model-variant fp32
```

Verify:

```bash
python -m src.verify.model_bundle \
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
- Bundle tasks keep those files in the install-time asset pack only.
- If a bundle namespace changes in Python, update the Android config/catalog and `tools.sync_android_bundle` mapping before syncing into BKMeeting.
