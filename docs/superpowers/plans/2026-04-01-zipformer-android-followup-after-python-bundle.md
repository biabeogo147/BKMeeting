# Zipformer Android Follow-Up After Python Bundle Plan Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Consume the approved Python-generated Zipformer bundle artifacts in `bkmeeting`, keep Android aligned with the Python contract, and stage QNN-targeted artifacts without switching the default runtime until bundle and provider support are proven.

**Architecture:** This phase depends on the Python-first outputs from `python-model-test/plans/2026-04-01-zipformer-python-first-bundle-qnn.md`. Android should stop hard-coding per-file acoustic metadata and instead resolve a bundle manifest for Zipformer. The first Android milestone is bundle-backed loading with the existing CPU ORT runtime; QNN provider integration stays behind a second gate because Android requires a custom ONNX Runtime build for QNN EP.

**Tech Stack:** Android Java, ONNX Runtime Android, modelassets install-time asset pack, instrumentation tests, Python-generated acoustic bundle artifacts

---

## Dependency On The Python Phase

Do not start this plan until the Python repo can provide and verify all of these:

- `python-model-test/test/test_acoustic_model_onnx.py` passes in both model-dir mode and bundle-manifest mode.
- `python-model-test/build/acoustic_bundle/zipformer/fp32/bundle_manifest.json` exists.
- `python-model-test/verify_acoustic_bundle.py` passes on the default sample set.
- An approved QNN-oriented artifact namespace exists for Zipformer, even if Android does not use it yet.
- README docs in `python-model-test` explain how the acoustic bundle is exported and tested.

## Scope To Lock

- This Android plan is a **follow-up**, not a replacement for the Python phase.
- The first Android deliverable is **bundle-backed loading**, not QNN offload.
- QNN artifacts may be staged in `modelassets`, but the default runtime must stay on the already-supported ORT path until a custom ORT QNN build exists and passes device validation.
- `vietasr-finetune` remains out of scope.

## Planned File Map

### Bundle Contract Consumption

- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/bundle/AsrBundleManifest.java` - parsed representation of the Python acoustic bundle manifest.
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/bundle/AsrBundleAssetResolver.java` - copy manifest and acoustic bundle files from `modelassets` into app-local storage.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java` - resolve from manifest instead of file-name-only config.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java` - replace per-file assumptions with bundle-root metadata.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java` - point Zipformer entries at bundle roots rather than naked file groups.

### Runtime And Tests

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java` - keep session creation generic for bundle-provided encoder/decoder/joiner paths.
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java` - load `tokens.txt` and model paths via bundle manifest.
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/bundle/AsrBundleManifestTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/bundle/AsrBundleAssetResolverTest.java`
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java` - replay Python fixtures on Android.

### Modelassets And Docs

- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/bundle_manifest.json` - synced from Python output.
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/sample_manifest.jsonl` - synced Python fixtures.
- Modify: `bkmeeting/modelassets/README.md` - document the acoustic bundle namespace and sync flow.
- Modify: `bkmeeting/docs/asr-postprocess-design.md` - document the bundle-backed acoustic runtime.

## Success Gates

Do not call the Android follow-up complete until all of these are true:

- Android loads Zipformer from a bundle manifest instead of per-file config strings.
- Bundle-backed loading works from debug APK and from asset pack packaging.
- Android instrumentation tests can replay the Python sample fixtures and match expected transcripts.
- The staged QNN namespace is present in `modelassets`, but the app does not switch to it by default yet.
- Docs explain that QNN runtime integration is a later gated phase.

## Task 1: Sync The Python Bundle Into Modelassets

**Files:**
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/bundle_manifest.json`
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/sample_manifest.jsonl`
- Modify: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Add a failing packaging check for a missing acoustic bundle manifest**
- [ ] **Step 2: Sync the approved Python FP32 bundle into `modelassets`**
- [ ] **Step 3: Document the sync source as the Python repo output**
- [ ] **Step 4: Verify packaging**

Run:

```powershell
cd bkmeeting
.\gradlew.bat :app:assembleDebug --no-daemon
jar tf appuild\outputspk\debugpp-debug.apk | Select-String 'assets/models/asr/zipformer/fp32/bundle_manifest.json'
```

Expected: the acoustic bundle manifest is packaged in the debug APK.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/modelassets/README.md bkmeeting/modelassets/src/main/assets/models/asr/zipformer/fp32
git commit -m "feat: stage python-generated zipformer fp32 bundle"
```

## Task 2: Add Android Bundle Manifest Parsing

**Files:**
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/bundle/AsrBundleManifest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/bundle/AsrBundleManifestTest.java`

- [ ] **Step 1: Write a failing unit test for manifest parsing**
- [ ] **Step 2: Run the test and verify failure**
- [ ] **Step 3: Implement the manifest model and parser**
- [ ] **Step 4: Re-run the test**

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/asr/bundle bkmeeting/app/src/test/java/com/navis/bkacs/asr/bundle/AsrBundleManifestTest.java
git commit -m "feat: add android parser for zipformer bundle manifest"
```

## Task 3: Resolve Acoustic Models From The Bundle Contract

**Files:**
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/bundle/AsrBundleAssetResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/bundle/AsrBundleAssetResolverTest.java`

- [ ] **Step 1: Write a failing test for bundle-backed path resolution**
- [ ] **Step 2: Run the test and verify failure**
- [ ] **Step 3: Implement the bundle asset resolver**
- [ ] **Step 4: Refactor path resolution to use the manifest**
- [ ] **Step 5: Re-run the tests**

Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/asr bkmeeting/app/src/test/java/com/navis/bkacs/asr/bundle/AsrBundleAssetResolverTest.java
git commit -m "feat: resolve zipformer paths from acoustic bundle manifest"
```

## Task 4: Keep The Existing ORT Runtime But Load From The Bundle

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/ModelPathResolverJavaTest.java`

- [ ] **Step 1: Write a failing test that the runtime still loads encoder/decoder/joiner from resolved bundle paths**
- [ ] **Step 2: Run the test and verify failure**
- [ ] **Step 3: Update runtime wiring without changing decode behavior**
- [ ] **Step 4: Re-run the tests**

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/main/java/com/navis/bkacs/asr/model bkmeeting/app/src/test/java/com/navis/bkacs/asr/model/ModelPathResolverJavaTest.java
git commit -m "feat: load zipformer runtime from bundle-backed paths"
```

## Task 5: Add Android Parity Tests Against Python Fixtures

**Files:**
- Create: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Create: `bkmeeting/app/src/androidTest/assets/asr/zipformer/fp32/...` - synced small fixture set from Python
- Modify: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Write instrumentation tests that replay the Python sample set**
- [ ] **Step 2: Run the test and verify failure before the fixture sync is complete**
- [ ] **Step 3: Sync fixtures from the Python bundle output**
- [ ] **Step 4: Re-run the instrumentation test**

Expected: PASS on emulator/device.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/app/src/androidTest bkmeeting/modelassets/README.md
git commit -m "test: add zipformer bundle parity instrumentation test"
```

## Task 6: Stage The QNN Artifact Namespace Without Switching The Default Runtime

**Files:**
- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/qnn-u16u8/...`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Copy only approved QNN artifacts from the Python repo output**
- [ ] **Step 2: Add a non-default catalog entry `zipformer/qnn-u16u8`**
- [ ] **Step 3: Document clearly that it is staged, not enabled by default**
- [ ] **Step 4: Verify packaging**

Expected: the QNN namespace is packaged, but the default runtime still uses the proven FP32 bundle path.

- [ ] **Step 5: Commit**

```bash
git add bkmeeting/modelassets bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java
git commit -m "feat: stage zipformer qnn artifact namespace for later android runtime work"
```

## Task 7: Write The Next Runtime Gate Explicitly

**Files:**
- Modify: `bkmeeting/modelassets/README.md`
- Modify: `bkmeeting/docs/asr-postprocess-design.md`
- Create: `bkmeeting/docs/superpowers/plans/2026-04-01-zipformer-android-qnn-runtime-gate.md`

- [ ] **Step 1: Document that Android QNN EP requires a custom ORT build**
- [ ] **Step 2: Document that no default switch happens before provider validation on real Snapdragon 8 Gen 2 hardware**
- [ ] **Step 3: Save a separate runtime-gate plan for custom ORT QNN integration and device profiling**

- [ ] **Step 4: Commit**

```bash
git add bkmeeting/modelassets/README.md bkmeeting/docs/asr-postprocess-design.md bkmeeting/docs/superpowers/plans/2026-04-01-zipformer-android-qnn-runtime-gate.md
git commit -m "docs: add runtime gate for android zipformer qnn integration"
```

## Relationship To Earlier Android QNN Planning

This follow-up plan should be treated as the practical successor to any earlier direct-to-Android QNN plan. Android work is now explicitly downstream of the Python bundle-and-verification phase instead of trying to solve quantization and Android consumption in one jump.
