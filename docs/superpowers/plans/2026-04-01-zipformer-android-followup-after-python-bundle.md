# Shared Android Model Bundle Follow-Up Plan Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Align `bkmeeting` with the shared Python `model_bundle` contract, introduce one Android bundle core used by both punctuation and ASR, migrate Zipformer loading onto that contract, and stage the evaluated `qnn_u16u8` candidate namespace without switching the default runtime until Android QNN support is proven.

**Architecture:** This phase depends on the updated shared-platform plan in `python-model-test/docs/superpowers/plans/2026-04-01-zipformer-python-first-bundle-qnn.md`. Android should stop treating punctuation and ASR bundles as separate architectural systems and instead use one shared bundle core for manifest parsing, asset resolution, and local path staging. Domain-specific runtime code remains separate where needed, but both postprocess and ASR must consume the same bundle contract and the same `modelassets` namespace conventions.

**Tech Stack:** Android Java, ONNX Runtime Android, ONNX Runtime Extensions Android, modelassets install-time asset pack, instrumentation tests, Python-generated shared bundle artifacts

---

## Dependency On The Python Phase

Do not start this plan until the Python repo can provide and verify all of these:

- `python-model-test/model_bundle` is the canonical bundle architecture.
- `python-model-test/acoustic_bundle` has been removed.
- `python -m export.model_bundle --project vpcd` works.
- `python -m export.model_bundle --project zipformer` works.
- `python -m verify.model_bundle --project vpcd` works.
- `python -m verify.model_bundle --project zipformer` works.
- `python-model-test/build/model_bundle/vpcd/fp32/bundle_manifest.json` exists.
- `python-model-test/build/model_bundle/zipformer/fp32/bundle_manifest.json` exists.
- `python-model-test/build/model_bundle/zipformer/qnn_u16u8/bundle_manifest.json` exists together with `quantization_report.json` and `evaluation_report.json`.
- Python docs explain that `zipformer/fp32` is the reference bundle and `zipformer/qnn_u16u8` is the evaluated candidate bundle.

## Scope To Lock

- This Android plan is a **follow-up**, not a replacement for the Python shared-platform phase.
- Introduce one Android bundle core used by both punctuation and ASR.
- Migrate punctuation onto the shared Android bundle core without changing current runtime behavior.
- Migrate Zipformer loading onto the shared Android bundle core using the FP32 reference bundle first.
- Stage `qnn_u16u8` in `modelassets`, but keep the default runtime on the proven FP32 path until Android QNN runtime integration is validated.
- `vietasr-finetune` remains out of scope.

## Planned File Map

### Shared Android Bundle Core

- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleManifest.java` - generic parsed representation of the Python shared bundle manifest.
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundlePaths.java` - local staged file paths and bundle metadata.
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolver.java` - copy manifest and bundle files from `modelassets` into app-local storage.
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleJson.java` - shared JSON parsing helpers for bundle metadata.
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleManifestTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolverTest.java`

### Punctuation Migration Onto The Shared Core

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java`
- Modify or delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java`
- Modify or delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/...` tests that currently assume punctuation-only bundle classes.
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`

### ASR Migration Onto The Shared Core

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`

### Modelassets And Docs

- Keep and sync: `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd/...` - shared bundle artifacts from Python `model_bundle` output.
- Create and sync: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/...` - Python FP32 reference bundle.
- Create and sync: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/...` - evaluated Python candidate bundle.
- Modify: `bkmeeting/modelassets/README.md` - document the shared `model_bundle` sync flow for both punctuation and ASR.
- Modify: `bkmeeting/docs/postprocess/README.md` - explain that punctuation now consumes the shared Android bundle core.
- Modify: `bkmeeting/docs/asr-postprocess-design.md` - explain that ASR also consumes the shared Android bundle core.

## Success Gates

Do not call this Android follow-up complete until all of these are true:

- Punctuation and ASR both resolve manifests and staged asset paths through the same Android bundle core.
- Bundle-backed loading works from debug APK and from asset pack packaging.
- Android punctuation parity tests still pass after migration to the shared core.
- Android ASR instrumentation tests can replay the Python Zipformer reference fixtures and match expected transcripts.
- The staged `qnn_u16u8` namespace is present in `modelassets`, but the app does not switch to it by default yet.
- Docs explain clearly that Android QNN runtime integration is a later gated phase.

## Task 1: Introduce The Shared Android Bundle Core

**Files:**
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleManifest.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundlePaths.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolver.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleJson.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleManifestTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolverTest.java`

- [ ] **Step 1: Write failing unit tests for generic manifest parsing and asset resolution**
- [ ] **Step 2: Run the tests and verify failure**
- [ ] **Step 3: Implement the shared Android bundle core**
- [ ] **Step 4: Re-run the tests**

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle
git commit -m "feat: add shared android model bundle core"
```

## Task 2: Migrate Punctuation Onto The Shared Android Bundle Core

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java`
- Modify or delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java`
- Modify or delete: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/postprocess/...`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`

- [ ] **Step 1: Write a failing test that punctuation resolves bundle paths through the shared core**
- [ ] **Step 2: Run the tests and verify failure**
- [ ] **Step 3: Rewire punctuation bundle consumption to the shared core without changing tokenizer/model behavior**
- [ ] **Step 4: Remove punctuation-only bundle classes if they become dead code**
- [ ] **Step 5: Re-run unit and instrumentation tests**

Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/postprocess bkmeeting/app/src/test/java/com/navis/bkacs/postprocess bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java
 git commit -m "refactor: migrate punctuation to shared android model bundle core"
```

## Task 3: Sync The Python Reference Bundles Into Modelassets

**Files:**
- Sync: `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd/...`
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/...`
- Modify: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Add failing packaging checks for missing bundle manifests**
- [ ] **Step 2: Sync the approved Python reference bundles into `modelassets`**
- [ ] **Step 3: Document the sync source as the Python shared `model_bundle` output**
- [ ] **Step 4: Verify packaging**

Run:

```powershell
cd bkmeeting
.\gradlew.bat :app:assembleDebug --no-daemon
jar tf app\build\outputs\apk\debug\app-debug.apk | Select-String 'assets/models/punctuation/vpcd/bundle_manifest.json|assets/models/asr/zipformer/fp32/bundle_manifest.json'
```

Expected: both manifests are packaged in the debug APK.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/modelassets/README.md bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32
git commit -m "feat: sync shared python reference bundles into modelassets"
```

## Task 4: Migrate ASR To The Shared Android Bundle Core

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/...`

- [ ] **Step 1: Write a failing test that ASR resolves encoder/decoder/joiner/tokens from the shared core**
- [ ] **Step 2: Run the tests and verify failure**
- [ ] **Step 3: Migrate ASR path resolution and runtime wiring to the shared bundle core**
- [ ] **Step 4: Re-run the tests**

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/asr bkmeeting/app/src/test/java/com/navis/bkacs/asr
git commit -m "refactor: migrate asr to shared android model bundle core"
```

## Task 5: Add Android Parity Tests Against Python Fixtures

**Files:**
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/...`
- Modify: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Write instrumentation tests that replay the Python Zipformer reference sample set**
- [ ] **Step 2: Run the test and verify failure before the fixture sync is complete**
- [ ] **Step 3: Sync fixtures from the Python shared bundle output**
- [ ] **Step 4: Re-run the instrumentation test**

Expected: PASS on emulator/device.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/androidTest bkmeeting/modelassets/README.md
git commit -m "test: add zipformer shared-bundle parity instrumentation test"
```

## Task 6: Stage The Evaluated `qnn_u16u8` Candidate Namespace Without Switching The Default Runtime

**Files:**
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/...`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Copy only approved `qnn_u16u8` candidate artifacts from the Python shared bundle output**
- [ ] **Step 2: Add a non-default catalog entry `zipformer/qnn_u16u8`**
- [ ] **Step 3: Document clearly that it is staged, not enabled by default**
- [ ] **Step 4: Verify packaging**

Expected: the `qnn_u16u8` namespace is packaged, but the default runtime still uses the proven FP32 reference bundle path.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/modelassets bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java
git commit -m "feat: stage zipformer qnn_u16u8 candidate namespace for later android runtime work"
```

## Task 7: Write The Android QNN Runtime Gate Explicitly

**Files:**
- Modify: `bkmeeting/modelassets/README.md`
- Modify: `bkmeeting/docs/postprocess/README.md`
- Modify: `bkmeeting/docs/asr-postprocess-design.md`
- Create: `bkmeeting/docs/superpowers/plans/2026-04-01-zipformer-android-qnn-runtime-gate.md`

- [ ] **Step 1: Document that Android QNN EP requires a custom ORT build**
- [ ] **Step 2: Document that no default switch happens before provider validation on real Snapdragon 8 Gen 2 hardware**
- [ ] **Step 3: Save a separate runtime-gate plan for custom ORT QNN integration and device profiling**

- [ ] **Step 4: Commit**

```bash
git add bkmeeting/modelassets/README.md bkmeeting/docs/postprocess/README.md bkmeeting/docs/asr-postprocess-design.md bkmeeting/docs/superpowers/plans/2026-04-01-zipformer-android-qnn-runtime-gate.md
git commit -m "docs: add runtime gate for shared android model bundle qnn integration"
```

## Relationship To The Updated Python Shared-Platform Phase

This follow-up plan is explicitly downstream of the Python shared-platform phase. Android should first consume the shared Python `model_bundle` contract for punctuation and Zipformer reference bundles, then stage the evaluated `qnn_u16u8` candidate namespace, and only later tackle custom ORT QNN integration on device.
