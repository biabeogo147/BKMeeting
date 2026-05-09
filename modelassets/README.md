# modelassets

`modelassets` is the install-time Play Asset Delivery pack that ships the ONNX models bundled inside the APK/AAB flow used by BKMeeting.

## Active runtime contract

The Android app now uses one shared manifest-driven bundle contract for:

- `models/punctuation/vpcd`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`

Each bundle is expected to contain:

- `bundle_manifest.json`
- runtime artifacts declared under `artifacts`
- optional test fixtures declared under `fixtures`

The shared Android runtime reads those bundles through `com.navis.bkacs.modelbundle`.

## Canonical namespaces

- `models/punctuation/vpcd`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`
- `models/asr/vietasr-finetune/fp32`
- `models/asr/vietasr-finetune/int8`

`zipformer/bundle-fp32` and `zipformer/int8` are no longer active namespaces in this repo.

## Folder contents

### `models/punctuation/vpcd`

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
- do not overwrite this active namespace with the fixed-shape candidate until the Android QNN branch chooses the production or staged namespace
- this is still executed by the current Android CPU session path until QNN EP runtime wiring and physical HTP validation are added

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

### `models/asr/vietasr-finetune/<variant>`

`vietasr-finetune` is still packaged in the legacy raw layout:

- `encoder*.onnx`
- `decoder*.onnx`
- `joiner*.onnx`
- `tokens.txt`

The current Java runtime still supports that raw fallback path for this model family only.

## Export and sync from `python-model-test`

### Punctuation bundle

Export from `python-model-test`:

```bash
python -m src.export.model_bundle \
  --project vpcd \
  --model-dir assets/vietnamese-punc-cap-denorm-v1 \
  --output-dir build/model_bundle/vpcd/vpcd_balanced \
  --asset-namespace models/punctuation/vpcd \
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
cp -R ../python-model-test/build/model_bundle/vpcd/vpcd_balanced/. \
  modelassets/src/main/assets/models/punctuation/vpcd/
```

For the NPU deployment branch, use the fixed-shape candidate instead of the dynamic `vpcd_balanced` reference:

```bash
cp -R ../python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128/. \
  modelassets/src/main/assets/models/punctuation/vpcd/
```

Only run this copy after the branch deliberately chooses the production namespace. The fixed candidate has model SHA256 `3A54567924281D472C8B271E0D5FCCB59652DF0C05A7A6D9CC586E17AB9888CA`, QDQ `QUInt16`/`QUInt8` quantization, and fixed model inputs `[1,1024]` and `[1,128]` for encoder and decoder sequences.

### Zipformer FP32 bundle

Export from `python-model-test`:

```bash
python -m src.export.model_bundle \
  --project zipformer \
  --model-dir assets/zipformer \
  --output-dir build/model_bundle/zipformer/bundle-fp32 \
  --asset-namespace models/asr/zipformer/fp32 \
  --model-variant fp32
```

Verify:

```bash
python -m src.verify.model_bundle \
  --project zipformer \
  --model-dir assets/zipformer \
  --bundle-dir build/model_bundle/zipformer/bundle-fp32
```

Sync into Android:

```bash
cp -R ../python-model-test/build/model_bundle/zipformer/bundle-fp32/. \
  modelassets/src/main/assets/models/asr/zipformer/fp32/
```

### Zipformer QNN bundle

After the Python quantize/export flow produces `build/zipformer`, sync the bundle files into Android:

```bash
mkdir -p modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8
cp ../python-model-test/build/zipformer/{bundle_manifest.json,encoder.onnx,decoder.onnx,joiner.onnx,tokens.txt,sample_manifest.jsonl,expected_outputs.jsonl} \
  modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/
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
- If a bundle namespace changes in Python, update the Android config/catalog before copying files into `modelassets`.
