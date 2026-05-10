# Android Post-process Runtime

This document describes the current Android punctuation runtime after the migration to the shared model-bundle architecture.

## Current architecture

The punctuation path is now:

1. `PostProcessConfig` selects the active model namespace.
2. `PunctuationModelPathResolver` resolves the shared bundle through `com.navis.bkacs.modelbundle`.
3. The runtime artifacts are staged under `filesDir/models/punctuation/vpcd/vpcd_balanced`.
4. `PunctuationOnnxSessionManager` loads `model.mobile.onnx`.
5. `OrtTokenizerSessionManager` loads `tokenizer.encode.onnx` and `tokenizer.decode.onnx` with ORT Extensions.
6. `OrtPunctuationTokenizer` reads tokenizer bridge maps and manifest metadata.
7. `PunctuationInferenceEngine` runs greedy seq2seq decoding.
8. `PunctuationRuntime` returns the post-processed text back to the ASR pipeline.

For `vpcd`, the shared bundle manifest now declares:

- `metadata.input_text_case = "lower"`

The Android tokenizer honors this flag before running the ORT tokenizer graph. This keeps VPCD stable when the upstream ASR transcript arrives in uppercase ASR-style text.

## What changed in this migration

- The punctuation runtime no longer uses punctuation-specific bundle classes.
- `PunctuationBundleManifest` was removed.
- `PunctuationBundleAssetResolver` was removed.
- Punctuation now uses the same shared bundle resolver pattern as Zipformer.
- The runtime now reads the current Python-exported manifest schema:
  - `artifacts`
  - `fixtures`
  - `metadata`

## Production assets

The active production namespace is:

- `models/punctuation/vpcd/vpcd_balanced`

Expected files:

- `bundle_manifest.json`
- `model.mobile.onnx`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`
- `golden_samples.jsonl`

Only runtime-required files are staged into local cache. `golden_samples.jsonl` stays as a fixture asset and is not copied into the production runtime cache.

## Android parity tests

### Punctuation tokenizer parity

`OrtPunctuationTokenizerParityTest` lives at:

- `app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`

The test uses:

- `app/src/androidTest/assets/postprocess/punctuation/vpcd`

It verifies that the Android ORT tokenizer path reproduces the exported `input_ids` from the Python golden samples.

### Punctuation golden output parity

`PunctuationBundleGoldenOutputTest` lives at:

- `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationBundleGoldenOutputTest.java`

It verifies that:

- the target app can load `models/punctuation/vpcd/vpcd_balanced` end to end
- `golden_samples.jsonl` matches the actual Android punctuation output
- uppercase ASR-style input is normalized correctly before tokenization

### Zipformer bundle parity

`ZipformerBundleParityTest` lives at:

- `app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`

The test uses:

- production bundle-backed Zipformer assets from `modelassets`
- stable Android golden fixtures from `app/src/androidTest/assets/asr/zipformer/fp32`
- sample audio already packaged in `app/src/main/baseassets/speech`

The Android ASR golden-sample fixture intentionally keeps only the stable sample subset so the instrumentation test stays useful and non-flaky on device.

## Useful commands

Run from `bkmeeting`:

### Unit tests

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

### Punctuation tokenizer parity

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizerParityTest \
  --no-daemon
```

### Punctuation golden output parity

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.PunctuationBundleGoldenOutputTest \
  --no-daemon
```

### Zipformer bundle parity

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest \
  --no-daemon
```

### Debug APK

```bash
./gradlew :app:assembleDebug --no-daemon
```

### Debug AAB

```bash
./gradlew :app:bundleDebug --no-daemon
```

## Notes

- Local debug APK builds mirror `modelassets` into the base APK so you can run directly from the IDE/emulator.
- Bundle builds keep the model files in the install-time asset pack.
- The runtime path stays the same in both modes because Android always resolves from `models/...`.
