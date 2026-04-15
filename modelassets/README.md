# modelassets

`modelassets` is the install-time Play Asset Delivery pack for model files that must ship inside the Android App Bundle.

## Current runtime contract

The Android app currently consumes two different asset styles:

- `models/punctuation/vpcd`
  - shared Python bundle layout
  - must include `bundle_manifest.json`
  - consumed by:
    - `postprocess.catalog.PunctuationModelCatalog`
    - `postprocess.storage.PunctuationModelPathResolver`
    - `postprocess.bundle.PunctuationBundleAssetResolver`
- `models/asr/<model>/<variant>`
  - raw ASR component files
  - no `bundle_manifest.json` yet
  - consumed by:
    - `asr.catalog.AsrModelCatalog`
- `models/asr/zipformer/bundle-fp32`
  - shared Python bundle layout staged for the future ASR bundle migration
  - includes `bundle_manifest.json`
  - not consumed by the checked-in Android runtime yet

## Current namespaces

- `models/punctuation/vpcd`
- `models/asr/zipformer/bundle-fp32`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/int8`
- `models/asr/vietasr-finetune/fp32`
- `models/asr/vietasr-finetune/int8`

## What belongs in each folder

### `models/punctuation/vpcd`

Expected files:

- `bundle_manifest.json`
- `model.mobile.onnx`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`
- `golden_samples.jsonl`

### `models/asr/zipformer/<variant>`

Expected files:

- `encoder-*.onnx`
- `decoder-*.onnx`
- `joiner-*.onnx`
- `tokens.txt`

The current ASR Java runtime still opens those four files directly. It does not read a Python bundle manifest yet.

### `models/asr/zipformer/bundle-fp32`

Expected files:

- `bundle_manifest.json`
- `encoder.onnx`
- `decoder.onnx`
- `joiner.onnx`
- `tokens.txt`
- `sample_manifest.jsonl`
- `expected_outputs.jsonl`

This folder is a staged Python-exported bundle for future Android migration work. The current Java ASR runtime does not read it yet.

## Canonical punctuation handoff from `python-model-test`

From `python-model-test/`, export the bundle:

```bash
python -m export.model_bundle \
  --project vpcd \
  --model-dir assets/vietnamese-punc-cap-denorm-v1 \
  --output-dir build/model_bundle/vpcd/vpcd_balanced \
  --asset-namespace models/punctuation/vpcd \
  --model-variant vpcd_balanced
```

Optional but recommended checks before copying:

```bash
python -m verify.model_bundle \
  --project vpcd \
  --model-dir assets/vietnamese-punc-cap-denorm-v1 \
  --bundle-dir build/model_bundle/vpcd/vpcd_balanced

python -m test.test_punctuation_model_onnx \
  --bundle-manifest build/model_bundle/vpcd/vpcd_balanced/bundle_manifest.json \
  --text "hom nay la buoi nham chuc cua toi phuoc thanh"
```

Then sync the exported bundle into Android:

```bash
cp -R ../python-model-test/build/model_bundle/vpcd/vpcd_balanced/. \
  modelassets/src/main/assets/models/punctuation/vpcd/
```

After that, the app reads:

- asset manifest path: `models/punctuation/vpcd/bundle_manifest.json`
- asset bundle dir: `models/punctuation/vpcd`
- local extracted cache dir: `models/punctuation/vpcd`

## Current ASR handoff

For ASR, the app is not on the shared bundle contract yet.

That means:

- Python `export.model_bundle --project zipformer` is useful for verification and research workflows
- Android deployment still uses raw component files under `modelassets/src/main/assets/models/asr/...`
- the current checked-in raw runtime paths remain:
  - `models/asr/zipformer/fp32`
  - `models/asr/zipformer/int8`
- the staged shared bundle path is:
  - `models/asr/zipformer/bundle-fp32`
- if you update Zipformer for Android today, copy `encoder`, `decoder`, `joiner`, and `tokens.txt` into the chosen ASR variant folder

### Export and stage a Zipformer bundle

From `python-model-test/`:

```bash
python -m export.model_bundle \
  --project zipformer \
  --model-dir assets/zipformer \
  --output-dir build/model_bundle/zipformer/bundle-fp32 \
  --asset-namespace models/asr/zipformer/bundle-fp32 \
  --model-variant bundle-fp32

python -m verify.model_bundle \
  --project zipformer \
  --model-dir assets/zipformer \
  --bundle-dir build/model_bundle/zipformer/bundle-fp32
```

Then stage the verified bundle into `modelassets`:

```bash
cp -R ../python-model-test/build/model_bundle/zipformer/bundle-fp32/. \
  modelassets/src/main/assets/models/asr/zipformer/bundle-fp32/
```

## Build and test after syncing assets

### Build a local debug APK

```bash
./gradlew :app:assembleDebug --no-daemon
```

### Run Android instrumentation tests

```bash
./gradlew :app:connectedDebugAndroidTest --no-daemon
```

### Build the app bundle

```bash
./gradlew :app:bundleDebug --no-daemon
```

## Important note

If a new punctuation bundle is exported with a different `asset_namespace`, update the Android catalog/config before copying the files. Right now the app expects the namespace to stay `models/punctuation/vpcd`.
