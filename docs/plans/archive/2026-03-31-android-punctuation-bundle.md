# Android Punctuation Bundle Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship `vietnamese-punc-cap-denorm-v1` inside the Android AAB as an install-time asset pack, with tokenizer parity to Python and without maintaining a handwritten tokenizer.

**Architecture:** Python becomes the single source of truth for the mobile bundle: it exports one approved mobile ONNX graph, tokenizer ONNX preprocessing/postprocessing graphs, a bundle manifest, and golden parity fixtures. Android loads that bundle from an install-time asset pack, registers ONNX Runtime Extensions for tokenizer sessions, copies the bundle into app-local storage, and keeps the existing greedy seq2seq decode loop only after tokenizer parity is proven.

**Tech Stack:** Python 3, Transformers, SentencePiece, ONNX Runtime, ONNX Runtime Extensions, Android Gradle asset-pack plugin, Java 11, JUnit4, Robolectric, Android instrumentation tests

---

## Assumptions To Lock Before Coding

- Ship exactly one mobile graph: `vpcd_balanced.onnx`, renamed inside the bundle to `model.mobile.onnx`.
- Export tokenizer artifacts from the Hugging Face tokenizer and never hand-maintain tokenization logic in Java again.
- Use an install-time Play Asset Delivery pack named `modelassets`; do not keep the large punctuation bundle in `app/src/main/assets`.
- Store the punctuation bundle under the namespaced asset path `models/punctuation/vpcd` so future bundles such as `models/asr/zipformer/...` can live in the same asset pack without changing the contract.
- Keep `maxDecodeLength = 128` unless parity or latency testing proves otherwise.
- If ONNX Runtime Extensions cannot export or run the BARTpho tokenizer correctly, stop after Task 2 and open a separate fallback plan for `SentencePiece + fairseq vocab mapping`. Do not revive `DictionaryPunctuationTokenizer`.

## Planned File Map

### Python Bundle Contract

- Create: `python-model-test/android_bundle/__init__.py` - package boundary for Android bundle helpers.
- Create: `python-model-test/android_bundle/manifest.py` - manifest schema, normalization rules, and serializer.
- Create: `python-model-test/android_bundle/golden_samples.py` - generate and validate tokenizer/output parity fixtures.
- Create: `python-model-test/android_bundle/exporter.py` - export tokenizer ONNX graphs, copy the chosen model variant, and write the bundle.
- Create: `python-model-test/export_android_punctuation_bundle.py` - CLI entry point for bundle generation.
- Create: `python-model-test/test/test_android_punctuation_bundle.py` - tests for manifest schema, bundle contents, and golden sample generation.
- Modify: `python-model-test/test/test_punctuation_onnx.py` - remove the hard-coded ONNX mismatch and allow smoke runs against the mobile bundle contract.

### Android Build And Delivery

- Modify: `bkmeeting/build.gradle.kts` - declare the Android asset-pack plugin version alongside the app plugin.
- Modify: `bkmeeting/settings.gradle.kts` - include the new asset pack module.
- Modify: `bkmeeting/app/build.gradle.kts` - register the asset pack module and add ONNX Runtime Extensions.
- Create: `bkmeeting/modelassets/build.gradle.kts` - install-time asset pack module configuration for shared model bundles.
- Create: `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd/.gitkeep` - placeholder root for the punctuation bundle inside the shared model asset pack.
- Create: `bkmeeting/scripts/postprocess/sync_android_punctuation_bundle.ps1` - deterministic sync from Python output to the asset pack directory.
- Modify: `bkmeeting/scripts/postprocess/README.md` - document the export and sync flow.

### Android Runtime

- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java` - parsed view of bundle metadata.
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java` - copy manifest and bundle files from install-time assets to app-local storage.
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtTokenizerSessionManager.java` - ONNX Runtime Extensions session creation for tokenizer graphs.
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizer.java` - tokenizer implementation backed by exported ONNX tokenizer graphs.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/PunctuationTokenizer.java` - keep the interface but align it to the bundle contract.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java` - resolve the bundle manifest and model files instead of dictionary/tokenizer text files.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java` - keep model-session logic focused on the seq2seq graph only.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java` - consume the new tokenizer while preserving decode-loop behavior.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java` - wire the bundle resolver, tokenizer, and model session together.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java` - keep fallback behavior unchanged while working with the bundle-backed processor.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java` - replace per-file tokenizer metadata with bundle-root metadata.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java` - point catalog entries at the bundle root and chosen mobile graph.
- Delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/DictionaryPunctuationTokenizer.java` - remove handwritten tokenization.

### Tests And Docs

- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/api/PostProcessConfigTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolverTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntimeTest.java`
- Delete: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/DictionaryPunctuationTokenizerTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerTest.java`
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessorInstrumentationTest.java`
- Modify: `bkmeeting/docs/asr-postprocess-design.md`

## Bundle Layout To Standardize

The Python exporter must emit this exact directory layout before any Android wiring happens:

```text
<bundle-root>/
  bundle_manifest.json
  model.mobile.onnx
  tokenizer.encode.onnx
  tokenizer.decode.onnx
  golden_samples.jsonl
```

The initial `bundle_manifest.json` schema should contain at least:

```json
{
  "bundle_version": 1,
  "model_name": "tourmii/vietnamese-punc-cap-denorm-v1",
  "model_variant": "vpcd_balanced",
  "asset_namespace": "models/punctuation/vpcd",
  "model_file": "model.mobile.onnx",
  "tokenizer_encode_file": "tokenizer.encode.onnx",
  "tokenizer_decode_file": "tokenizer.decode.onnx",
  "golden_samples_file": "golden_samples.jsonl",
  "pad_token_id": 1,
  "eos_token_id": 2,
  "decoder_start_token_id": 2,
  "max_source_length": 1024,
  "max_decode_length": 128
}
```

## Task 1: Lock The Android Bundle Contract In Python

**Files:**
- Create: `python-model-test/test/test_android_punctuation_bundle.py`
- Create: `python-model-test/android_bundle/__init__.py`
- Create: `python-model-test/android_bundle/manifest.py`
- Create: `python-model-test/android_bundle/golden_samples.py`
- Modify: `python-model-test/test/test_punctuation_onnx.py`

- [ ] Write a failing test that asserts the manifest schema above, the normalized filenames, and the selected model variant `vpcd_balanced`.
- [ ] Write a failing test that serializes one golden sample with `raw_text`, `input_ids`, and `expected_output`.
- [ ] Update `python-model-test/test/test_punctuation_onnx.py` so the smoke runner accepts `--onnx-path` and `--bundle-manifest` instead of hard-coding `onnx/vpcd_balanced.onnx`.
- [ ] Run: `py -3 -m pytest python-model-test/test/test_android_punctuation_bundle.py -q`
- [ ] Expected: FAIL because `android_bundle` helpers do not exist yet.
- [ ] Implement `manifest.py` with dataclass-style parsing/serialization and filename normalization helpers.
- [ ] Implement `golden_samples.py` with helpers to build deterministic JSONL fixtures from tokenizer ids and generated text.
- [ ] Re-run: `py -3 -m pytest python-model-test/test/test_android_punctuation_bundle.py -q`
- [ ] Expected: PASS with the new manifest and fixture helpers.
- [ ] Commit:

```bash
git add python-model-test/test/test_android_punctuation_bundle.py python-model-test/android_bundle/__init__.py python-model-test/android_bundle/manifest.py python-model-test/android_bundle/golden_samples.py python-model-test/test/test_punctuation_onnx.py
git commit -m "test: lock android punctuation bundle contract"
```

## Task 2: Export The Mobile Bundle And Sync It Into Android

**Files:**
- Create: `python-model-test/android_bundle/exporter.py`
- Create: `python-model-test/export_android_punctuation_bundle.py`
- Create: `bkmeeting/scripts/postprocess/sync_android_punctuation_bundle.ps1`
- Modify: `bkmeeting/scripts/postprocess/README.md`

- [ ] Write a failing exporter test in `python-model-test/test/test_android_punctuation_bundle.py` that expects `bundle_manifest.json`, `model.mobile.onnx`, `tokenizer.encode.onnx`, `tokenizer.decode.onnx`, and `golden_samples.jsonl` in the output directory.
- [ ] Run: `py -3 -m pytest python-model-test/test/test_android_punctuation_bundle.py -q`
- [ ] Expected: FAIL because the exporter CLI and sync script do not exist yet.
- [ ] Implement `android_bundle/exporter.py` so it:
- [ ] Loads `AutoTokenizer.from_pretrained(...)`.
- [ ] Calls `gen_processing_models(...)` from `onnxruntime_extensions`.
- [ ] Normalizes tokenizer graph filenames to `tokenizer.encode.onnx` and `tokenizer.decode.onnx`.
- [ ] Copies `python-model-test/assets/vietnamese-punc-cap-denorm-v1/onnx/vpcd_balanced.onnx` to `model.mobile.onnx`.
- [ ] Writes `bundle_manifest.json`.
- [ ] Writes `golden_samples.jsonl` using the Python ONNX smoke pipeline.
- [ ] Implement `export_android_punctuation_bundle.py` as the CLI wrapper around the exporter module.
- [ ] Implement `bkmeeting/scripts/postprocess/sync_android_punctuation_bundle.ps1` so it deletes stale bundle files in `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd` and copies in the freshly exported bundle atomically.
- [ ] Update `bkmeeting/scripts/postprocess/README.md` with the exact export and sync commands.
- [ ] Run: `py -3 python-model-test/export_android_punctuation_bundle.py --model-dir python-model-test/assets/vietnamese-punc-cap-denorm-v1 --output-dir python-model-test/build/android_bundle/vpcd --model-variant vpcd_balanced`
- [ ] Expected: command exits 0 and writes the standardized bundle layout.
- [ ] Run: `powershell -ExecutionPolicy Bypass -File bkmeeting/scripts/postprocess/sync_android_punctuation_bundle.ps1 -BundleDir python-model-test/build/android_bundle/vpcd -AssetPackDir bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd`
- [ ] Expected: destination directory contains only the new bundle files.
- [ ] Re-run: `py -3 -m pytest python-model-test/test/test_android_punctuation_bundle.py -q`
- [ ] Expected: PASS with exporter coverage.
- [ ] Commit:

```bash
git add python-model-test/android_bundle/exporter.py python-model-test/export_android_punctuation_bundle.py bkmeeting/scripts/postprocess/sync_android_punctuation_bundle.ps1 bkmeeting/scripts/postprocess/README.md python-model-test/test/test_android_punctuation_bundle.py
git commit -m "feat: export android punctuation bundle"
```

## Task 3: Move Delivery From App Assets To An Install-Time Asset Pack

**Files:**
- Modify: `bkmeeting/build.gradle.kts`
- Modify: `bkmeeting/settings.gradle.kts`
- Modify: `bkmeeting/app/build.gradle.kts`
- Create: `bkmeeting/modelassets/build.gradle.kts`
- Create: `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd/.gitkeep`
- Delete: `bkmeeting/app/src/main/assets/vietnamese-punc-cap-denorm-v1/` after the asset pack build passes

- [ ] Add the `com.android.asset-pack` plugin declaration in `bkmeeting/build.gradle.kts`.
- [ ] Include `:modelassets` in `bkmeeting/settings.gradle.kts`.
- [ ] Add `assetPacks += listOf(":modelassets")` and `implementation("com.microsoft.onnxruntime:onnxruntime-extensions-android:0.13.0")` in `bkmeeting/app/build.gradle.kts`.
- [ ] Create `bkmeeting/modelassets/build.gradle.kts` with:
- [ ] `plugins { id("com.android.asset-pack") }`
- [ ] `assetPack { packName.set("modelassets"); dynamicDelivery { deliveryType.set("install-time") } }`
- [ ] Create the initial asset directory and seed it with `.gitkeep`.
- [ ] Run the sync script again so the asset pack contains the generated bundle.
- [ ] Build: `cd bkmeeting; .\gradlew.bat :app:bundleDebug`
- [ ] Expected: PASS and the generated AAB contains a `modelassets` asset pack with the punctuation bundle at `models/punctuation/vpcd`.
- [ ] Remove the old checked-in directory `bkmeeting/app/src/main/assets/vietnamese-punc-cap-denorm-v1/`.
- [ ] Re-run: `cd bkmeeting; .\gradlew.bat :app:bundleDebug`
- [ ] Expected: PASS with no punctuation model left in the base app assets.
- [ ] Commit:

```bash
git add bkmeeting/build.gradle.kts bkmeeting/settings.gradle.kts bkmeeting/app/build.gradle.kts bkmeeting/modelassets/build.gradle.kts bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd
git rm -r bkmeeting/app/src/main/assets/vietnamese-punc-cap-denorm-v1
git commit -m "build: move punctuation bundle to install-time asset pack"
```

## Task 4: Add Bundle Parsing And ORT Extensions Tokenizer Sessions

**Files:**
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtTokenizerSessionManager.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizer.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/PunctuationTokenizer.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolverTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerTest.java`

- [ ] Replace `PunctuationModelPathResolverTest` with failing assertions for bundle-manifest resolution instead of `dict.txt` and `sentencepiece.bpe.model`.
- [ ] Create a failing `OrtPunctuationTokenizerTest` that uses a fake session runner to verify `encode()` and `decode()` delegate to tokenizer ONNX sessions and respect manifest token ids.
- [ ] Run: `cd bkmeeting; .\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.postprocess.storage.PunctuationModelPathResolverTest" --tests "com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizerTest"`
- [ ] Expected: FAIL because the bundle classes and tokenizer session manager do not exist yet.
- [ ] Implement `PunctuationBundleManifest.java` to parse `bundle_manifest.json` copied from app assets.
- [ ] Implement `PunctuationBundleAssetResolver.java` to copy `bundle_manifest.json`, `model.mobile.onnx`, tokenizer graphs, and `golden_samples.jsonl` from `models/punctuation/vpcd/...` in the asset pack to `filesDir`.
- [ ] Implement `OrtTokenizerSessionManager.java` with `SessionOptions.registerCustomOpLibrary(OrtxPackage.getLibraryPath())`.
- [ ] Implement `OrtPunctuationTokenizer.java` so `encode()` runs `tokenizer.encode.onnx` and `decode()` runs `tokenizer.decode.onnx`.
- [ ] Update `PunctuationTokenizer.java` only as needed to support the new implementation without widening the public surface.
- [ ] Update `PunctuationModelPathResolver.java` to return bundle-driven file paths rather than dictionary/config file paths.
- [ ] Re-run: `cd bkmeeting; .\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.postprocess.storage.PunctuationModelPathResolverTest" --tests "com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizerTest"`
- [ ] Expected: PASS.
- [ ] Commit:

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtTokenizerSessionManager.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizer.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/PunctuationTokenizer.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolverTest.java bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerTest.java
git commit -m "feat: add bundle-backed ort tokenizer runtime"
```

## Task 5: Rewire Postprocess Runtime Around The Bundle Contract

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntimeTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/api/PostProcessConfigTest.java`
- Delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/DictionaryPunctuationTokenizer.java`
- Delete: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/DictionaryPunctuationTokenizerTest.java`

- [ ] Write failing unit tests that expect `PostProcessConfig` and `PunctuationModelCatalog` to describe a bundle root plus manifest filename instead of dictionary/tokenizer file names.
- [ ] Update `PunctuationInferenceEngineTest` to exercise the existing decode loop with the new tokenizer interface and bundle metadata.
- [ ] Update `PunctuationRuntimeTest` to keep fallback-to-raw-text behavior while constructing the processor through the bundle-backed path.
- [ ] Run: `cd bkmeeting; .\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.postprocess.api.PostProcessConfigTest" --tests "com.navis.bkacs.postprocess.model.PunctuationInferenceEngineTest" --tests "com.navis.bkacs.postprocess.runtime.PunctuationRuntimeTest"`
- [ ] Expected: FAIL because production code still assumes dictionary assets.
- [ ] Simplify `PostProcessConfig.ModelConfig` so it stores `assetsBundleDir`, `bundleManifestFileName`, `localModelSubdir`, and `isRealtime`.
- [ ] Update `PunctuationModelCatalog` to point at `models/punctuation/vpcd` bundle assets inside `modelassets` and the single mobile graph contract.
- [ ] Update `PunctuationProcessor` to create `PunctuationBundleAssetResolver`, `PunctuationBundleManifest`, `OrtPunctuationTokenizer`, and `PunctuationOnnxSessionManager` in that order.
- [ ] Keep `PunctuationInferenceEngine` responsible for greedy seq2seq decoding only; do not move tokenization logic back into it.
- [ ] Keep `PunctuationRuntime` fallback behavior exactly as today.
- [ ] Delete `DictionaryPunctuationTokenizer.java` and its unit test.
- [ ] Re-run: `cd bkmeeting; .\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.postprocess.api.PostProcessConfigTest" --tests "com.navis.bkacs.postprocess.model.PunctuationInferenceEngineTest" --tests "com.navis.bkacs.postprocess.runtime.PunctuationRuntimeTest"`
- [ ] Expected: PASS.
- [ ] Commit:

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/api/PostProcessConfigTest.java bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntimeTest.java
git rm bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/DictionaryPunctuationTokenizer.java bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/DictionaryPunctuationTokenizerTest.java
git commit -m "refactor: switch punctuation runtime to bundle contract"
```

## Task 6: Prove Tokenizer Parity And Refresh Docs

**Files:**
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessorInstrumentationTest.java`
- Modify: `bkmeeting/docs/asr-postprocess-design.md`

- [ ] Create `OrtPunctuationTokenizerParityTest` that loads `golden_samples.jsonl` from the copied bundle and asserts Android `encode()` ids match Python ids sample-by-sample.
- [ ] Create `PunctuationProcessorInstrumentationTest` that loads the same golden samples and asserts end-to-end generated text matches Python `expected_output`.
- [ ] Build and install the bundle build: `cd bkmeeting; .\gradlew.bat :app:bundleDebug`
- [ ] Deploy the bundle build with bundletool or the IDE run configuration that installs from AAB rather than a standalone APK.
- [ ] Run: `cd bkmeeting; .\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizerParityTest,com.navis.bkacs.postprocess.runtime.PunctuationProcessorInstrumentationTest`
- [ ] Expected: PASS on a real device or emulator that receives the install-time asset pack.
- [ ] Run the full focused regression suite: `cd bkmeeting; .\gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest`
- [ ] Expected: PASS.
- [ ] Update `bkmeeting/docs/asr-postprocess-design.md` so it documents:
- [ ] The shared install-time asset pack `modelassets`.
- [ ] The punctuation bundle namespace `models/punctuation/vpcd`.
- [ ] The Python-owned mobile bundle contract.
- [ ] The removal of the handwritten tokenizer.
- [ ] The parity test gate for future model updates.
- [ ] Commit:

```bash
git add bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessorInstrumentationTest.java bkmeeting/docs/asr-postprocess-design.md
git commit -m "test: add android parity coverage for punctuation bundle"
```

## Final Verification Checklist

- [ ] `py -3 -m pytest python-model-test/test/test_android_punctuation_bundle.py -q`
- [ ] `py -3 python-model-test/test/test_punctuation_onnx.py --bundle-manifest python-model-test/build/android_bundle/vpcd/bundle_manifest.json --text "hom nay la buoi nham chuc cua toi phuoc thanh"`
- [ ] `powershell -ExecutionPolicy Bypass -File bkmeeting/scripts/postprocess/sync_android_punctuation_bundle.ps1 -BundleDir python-model-test/build/android_bundle/vpcd -AssetPackDir bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd`
- [ ] `cd bkmeeting; .\gradlew.bat :app:testDebugUnitTest`
- [ ] `cd bkmeeting; .\gradlew.bat :app:bundleDebug`
- [ ] `cd bkmeeting; .\gradlew.bat :app:connectedDebugAndroidTest`

## Notes For The Implementer

- Keep `PunctuationInferenceEngine` small. The new complexity belongs in bundle resolution and tokenizer session management, not in the decode loop.
- Do not cache absolute asset-pack locations across app updates. Copy the bundle into `filesDir` every time the install stamp changes, just as the current resolver already does for app assets.
- Treat `bundle_manifest.json` as the only metadata contract Android is allowed to read. Do not re-parse Hugging Face `config.json`, `tokenizer_config.json`, or `dict.txt` from Android once the bundle contract exists.
- The first parity milestone is tokenizer ids. Do not continue to latency tuning or cleanup if tokenizer parity is still failing.
