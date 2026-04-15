# BKMeeting Shared Bundle Runtime Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move BKMeeting onto one manifest-driven Android runtime for the new Python-exported model bundles, keep `vpcd` on its existing bundle contract, migrate `zipformer` FP32 onto the same contract, and stage the balanced `qnn_u16u8` candidate without making it the default runtime.

**Architecture:** Introduce a shared Android `modelbundle` core that parses `bundle_manifest.json`, copies bundle artifacts from `modelassets` into app-local storage, and returns resolved local file paths for both punctuation and ASR. Then migrate punctuation to use that shared core, migrate ASR from raw file-name wiring to manifest-driven bundle wiring, promote `models/asr/zipformer/fp32` to the canonical bundle namespace, and keep `models/asr/zipformer/qnn_u16u8` as a staged non-default option until Android QNN runtime support is proven.

**Tech Stack:** Android Java, ONNX Runtime Android, ONNX Runtime Extensions Android, Play Asset Delivery `modelassets`, Python-generated `model_bundle` artifacts, Android unit tests, Android instrumentation tests

---

## Current Repository Reality

This plan supersedes the older follow-up assumptions in `2026-04-01-zipformer-android-followup-after-python-bundle.md`.

Current state in this repo:

- `vpcd` already ships as a shared Python bundle under `modelassets/src/main/assets/models/punctuation/vpcd`.
- The Android punctuation runtime already reads `bundle_manifest.json`, but it still uses punctuation-specific bundle classes instead of a shared Android bundle core.
- The checked-in ASR runtime still reads raw asset filenames from `AsrConfig.ModelConfig`.
- `zipformer` already has a staged shared bundle under `modelassets/src/main/assets/models/asr/zipformer/bundle-fp32`, but the app does not consume it.
- The app still uses raw `models/asr/zipformer/fp32` and `models/asr/zipformer/int8` asset layouts.
- `app/src/main/baseassets/speech/sample-1.mp3` and `app/src/main/baseassets/speech/sample-2.wav` already exist and should be reused for Android parity tests.

## Scope Lock

- In scope:
  - one shared Android bundle core for both punctuation and ASR
  - migration of punctuation bundle loading onto that shared core
  - migration of `zipformer/fp32` from raw assets to manifest-driven bundle loading
  - staging `zipformer/qnn_u16u8` as a non-default bundle-backed catalog option
  - sync and cleanup of `modelassets` so there is one canonical namespace per active model
  - unit tests, instrumentation parity tests, docs, and dead-code cleanup caused by the migration
- Out of scope:
  - custom Android QNN EP integration
  - switching the default runtime to `qnn_u16u8`
  - migrating `vietasr-finetune`
  - changing the punctuation model contract again

## Canonical Namespace Decisions

Lock these before implementation:

- Keep punctuation canonical at `models/punctuation/vpcd`
- Promote Zipformer FP32 canonical bundle path to `models/asr/zipformer/fp32`
- Promote Zipformer quantized candidate canonical bundle path to `models/asr/zipformer/qnn_u16u8`
- Remove `models/asr/zipformer/bundle-fp32` after the migration is complete so there is not a second source of truth for the same FP32 bundle
- Keep `models/asr/zipformer/int8` raw legacy assets out of the active path; remove them only if nothing references them after the migration

## Planned File Map

### Shared Android Bundle Core

- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleManifest.java` - generic parsed representation of the Python `bundle_manifest.json`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundlePaths.java` - resolved local staged bundle paths plus metadata
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolver.java` - shared asset-pack to local-files resolver
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleJson.java` - shared JSON helpers
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleManifestTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolverTest.java`

### Punctuation Migration

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtTokenizerSessionManager.java`
- Delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java`
- Delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolverTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerTest.java`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`

### ASR Migration

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/tokenizer/BpeTokenizer.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/ModelPathResolverJavaTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/OnnxSessionManagerTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceEngineJavaTest.java`

### Android Instrumentation Parity Coverage

- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/bundle_manifest.json`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/sample_manifest.jsonl`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/expected_outputs.jsonl`
- Optionally create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/tokens.txt` only if the test should avoid reading packaged main assets

### Modelassets And Docs

- Replace contents: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/...` with the Python FP32 bundle artifacts
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/...`
- Remove: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/bundle-fp32/...`
- Modify: `bkmeeting/modelassets/README.md`
- Modify: `bkmeeting/docs/asr-postprocess-design.md`
- Modify: `bkmeeting/docs/postprocess/README.md`

## Success Gates

Do not call this migration complete until all of these are true:

- Punctuation and ASR both resolve manifests and staged local paths through `com.navis.bkacs.modelbundle`
- The active default ASR option is a bundle-backed `zipformer/fp32` configuration
- `StreamingInferenceEngine` loads `tokens.txt` from the resolved local bundle path, not directly from `assets/...`
- `models/asr/zipformer/fp32` contains exactly one canonical FP32 bundle layout
- `models/asr/zipformer/bundle-fp32` no longer exists
- `models/asr/zipformer/qnn_u16u8` is packaged and selectable, but not the default
- `:app:testDebugUnitTest` passes
- `:app:connectedDebugAndroidTest` passes for both punctuation parity and Zipformer parity
- `:app:assembleDebug` passes
- `:app:bundleDebug` passes

## Task 1: Add The Shared Android Bundle Core

**Files:**
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleManifest.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundlePaths.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolver.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleJson.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleManifestTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolverTest.java`

- [ ] **Step 1: Write failing unit tests for generic manifest parsing**

Cover at least:
- parsing `project`, `model_variant`, `asset_namespace`
- parsing `artifacts`, `fixtures`, `metadata`
- missing required fields fail loudly

- [ ] **Step 2: Write failing unit tests for generic asset resolution**

Cover at least:
- manifest copied into `filesDir/<localModelSubdir>`
- only runtime-required files are copied
- install stamp invalidates stale cache

- [ ] **Step 3: Run the new tests and verify failure**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.modelbundle.*" --no-daemon
```

Expected: FAIL because the shared bundle core does not exist yet.

- [ ] **Step 4: Implement the shared bundle core**

Requirements:
- manifest parser must stay generic and not mention punctuation-specific or ASR-specific field names
- asset resolver must accept an assets bundle dir, manifest file name, and local subdir
- resolved output must expose a typed way to access local artifact file paths by logical artifact key

- [ ] **Step 5: Re-run the tests**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.modelbundle.*" --no-daemon
```

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle
git commit -m "feat: add shared android model bundle core"
```

## Task 2: Migrate Punctuation To The Shared Bundle Core

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtTokenizerSessionManager.java`
- Delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java`
- Delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolverTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerTest.java`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`

- [ ] **Step 1: Write a failing unit test that punctuation path resolution now flows through `modelbundle`**
- [ ] **Step 2: Run the punctuation unit tests and verify failure**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.postprocess.*" --no-daemon
```

Expected: FAIL because punctuation still depends on punctuation-only bundle classes.

- [ ] **Step 3: Rewire punctuation path resolution and processor setup onto the shared core**

Requirements:
- preserve current `vpcd` runtime behavior
- keep `golden_samples.jsonl` unused by production runtime
- do not re-introduce handwritten tokenizer logic

- [ ] **Step 4: Delete punctuation-only bundle classes once all references are gone**
- [ ] **Step 5: Re-run unit and instrumentation parity coverage**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.postprocess.*" --no-daemon
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizerParityTest --no-daemon
```

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/postprocess bkmeeting/app/src/test/java/com/navis/bkacs/postprocess bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java
git commit -m "refactor: migrate punctuation to shared android bundle core"
```

## Task 3: Migrate ASR Config And Runtime Wiring To Manifest-Driven Bundles

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/tokenizer/BpeTokenizer.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/ModelPathResolverJavaTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/OnnxSessionManagerTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceEngineJavaTest.java`

- [ ] **Step 1: Write failing tests for bundle-backed ASR config and model-path resolution**

Cover at least:
- `AsrConfig.ModelConfig` carries bundle dir + manifest file name instead of raw encoder/decoder/joiner filenames
- resolved local paths include `encoder`, `decoder`, `joiner`, `tokens`, and manifest metadata
- `StreamingInferenceEngine` reads tokenizer vocabulary from a resolved local file path

- [ ] **Step 2: Run the ASR unit tests and verify failure**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.asr.*" --no-daemon
```

Expected: FAIL because the ASR runtime still assumes raw asset filenames.

- [ ] **Step 3: Implement manifest-driven ASR loading**

Requirements:
- `AsrModelCatalog` default option becomes bundle-backed `zipformer/fp32`
- `ModelPathResolver` must use the shared `ModelBundleAssetResolver`
- `ResolvedModelPaths` must include the local `tokens.txt` path
- `BpeTokenizer` must gain a file-based loader so it can read the staged `tokens.txt`
- `StreamingInferenceEngine` must stop calling `context.getAssets().open(...)` for the active tokenizer

- [ ] **Step 4: Re-run the ASR unit tests**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.asr.*" --no-daemon
```

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/asr bkmeeting/app/src/test/java/com/navis/bkacs/asr
git commit -m "refactor: migrate asr to manifest-driven bundle runtime"
```

## Task 4: Promote Canonical Bundle Namespaces In `modelassets`

**Files:**
- Replace contents: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/...`
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/...`
- Remove: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/bundle-fp32/...`
- Modify: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Copy the approved Python FP32 bundle into `models/asr/zipformer/fp32`**

Required contents:
- `bundle_manifest.json`
- `encoder.onnx`
- `decoder.onnx`
- `joiner.onnx`
- `tokens.txt`
- `sample_manifest.jsonl`
- `expected_outputs.jsonl`

- [ ] **Step 2: Copy the approved Python balanced candidate bundle into `models/asr/zipformer/qnn_u16u8`**

Keep:
- `quantization_report.json`
- `evaluation_report.json`

- [ ] **Step 3: Remove the temporary `bundle-fp32` staging namespace**
- [ ] **Step 4: Update `modelassets/README.md` so the canonical ASR paths are bundle-based**
- [ ] **Step 5: Verify packaging**

Run:

```bash
./gradlew :app:assembleDebug --no-daemon
./gradlew :app:bundleDebug --no-daemon
```

Expected: PASS for both tasks.

- [ ] **Step 6: Commit**

```bash
git add bkmeeting/modelassets bkmeeting/modelassets/README.md
git commit -m "feat: promote bundle-backed zipformer namespaces in modelassets"
```

## Task 5: Add Android Zipformer Bundle Parity Instrumentation Coverage

**Files:**
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/bundle_manifest.json`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/sample_manifest.jsonl`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/expected_outputs.jsonl`
- Optionally create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/tokens.txt`

- [ ] **Step 1: Write a failing instrumentation test that replays the Python FP32 bundle fixture set**

Test behavior:
- read bundle metadata from `androidTest/assets/asr/zipformer/fp32`
- use the real app runtime classes, not a duplicated test-only decoder
- load sample audio from `app/src/main/baseassets/speech/sample-1.mp3` and `speech/sample-2.wav`
- compare final transcript output against `expected_outputs.jsonl`

- [ ] **Step 2: Run the test and verify failure**

Run:

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest --no-daemon
```

Expected: FAIL before the bundle-backed ASR runtime is fully wired.

- [ ] **Step 3: Sync the fixture subset from the Python FP32 bundle output**
- [ ] **Step 4: Re-run the instrumentation test**

Run:

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest --no-daemon
```

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/androidTest
git commit -m "test: add zipformer bundle parity instrumentation coverage"
```

## Task 6: Expose But Do Not Default To `zipformer/qnn_u16u8`

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `bkmeeting/modelassets/README.md`
- Modify: `bkmeeting/docs/asr-postprocess-design.md`

- [ ] **Step 1: Add a catalog option for `zipformer/qnn_u16u8`**
- [ ] **Step 2: Keep `zipformer/fp32` as the default selected model**
- [ ] **Step 3: Document clearly that `qnn_u16u8` is staged and selectable, but not the default**
- [ ] **Step 4: Re-run packaging and core tests**

Run:

```bash
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:assembleDebug --no-daemon
```

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java bkmeeting/modelassets/README.md bkmeeting/docs/asr-postprocess-design.md
git commit -m "feat: stage zipformer qnn candidate without switching default runtime"
```

## Task 7: Final Documentation And Dead-Code Cleanup

**Files:**
- Modify: `bkmeeting/docs/asr-postprocess-design.md`
- Modify: `bkmeeting/docs/postprocess/README.md`
- Modify: `bkmeeting/modelassets/README.md`
- Delete any dead ASR or punctuation bundle helper classes made obsolete by the shared core

- [ ] **Step 1: Remove dead classes, fields, and helper methods created by the old raw-ASR or punctuation-only bundle flow**
- [ ] **Step 2: Update docs so they describe the new canonical bundle-backed runtime**
- [ ] **Step 3: Run the full verification sweep**

Run:

```bash
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:connectedDebugAndroidTest --no-daemon
./gradlew :app:assembleDebug --no-daemon
./gradlew :app:bundleDebug --no-daemon
```

Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add bkmeeting/app/src/main/java bkmeeting/docs/asr-postprocess-design.md bkmeeting/docs/postprocess/README.md bkmeeting/modelassets/README.md
git commit -m "docs: finalize shared bundle runtime migration"
```

## Notes For The Implementer

- Prefer deleting obsolete bundle-specific code over keeping adapters around "just in case".
- Do not preserve `bundle-fp32` after the migration; that folder should disappear once `models/asr/zipformer/fp32` becomes the bundle source of truth.
- Do not let `StreamingInferenceEngine` read tokenizer vocabulary from `assets/...` after the migration. The resolved local bundle path must be the only runtime truth.
- Reuse the existing main asset speech samples for parity coverage instead of creating duplicate audio fixtures.
- If Android-side QNN runtime work needs a custom ONNX Runtime build, that should become a separate follow-up plan after this migration lands cleanly.
