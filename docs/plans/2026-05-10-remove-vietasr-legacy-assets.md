# Modelassets Contract Cleanup And Python Handoff Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Clean BKMeeting's Android model asset contract by removing unused `vietasr-finetune`, fixing manifest drift, organizing VPCD baseline/QNN variants under one family folder, and adding a Python handoff command so future bundle syncs do not rely on manual copy steps.

**Architecture:** Keep Zipformer FP32 and `qnn_u16u8` as the only ASR model families in Android. Delete `vietasr-finetune` packaged assets and the raw ASR resolver path, enforce modelassets manifest correctness with JVM tests, keep VPCD CPU baseline and fixed-shape QNN assets as sibling variants, and make `python-model-test` own Android sync/handoff conventions.

**Tech Stack:** Android Java, Gradle/Kotlin DSL, Play Asset Delivery asset packs, JUnit4, Android instrumentation test compile, Python 3.10+, pathlib/shutil, pytest.

---

## Current Starting Point

## Implementation Status

Completed on 2026-05-10:

- BKMeeting ASR catalog now exposes only `zipformer/fp32` and `zipformer/qnn_u16u8`.
- Legacy raw ASR config/resolver fields were removed from the Android runtime surface.
- `modelassets` no longer contains unused ASR asset directories.
- `modelassets` now carries VPCD sibling variants: `models/punctuation/vpcd/vpcd_balanced` and `models/punctuation/vpcd/qnn_fixed_1024x128`.
- `PunctuationModelCatalog` exposes both VPCD variants from the default `modelassets` pack.
- Zipformer FP32 manifest now matches `models/asr/zipformer/fp32`.
- `python-model-test` now provides `python -m tools.sync_android_bundle` for Android handoff.
- Verification passed for Android unit tests, debug build, instrumentation APK compile, Python pytest, APK asset inspection, and whitespace checks.

Current ASR asset families:

```text
models/asr/zipformer/fp32              shared bundle
models/asr/zipformer/qnn_u16u8         shared bundle
```

The user has confirmed `vietasr-finetune` is no longer needed and has been removed completely.

## Target State

Only these ASR model asset namespaces remain:

```text
models/asr/zipformer/fp32
models/asr/zipformer/qnn_u16u8
```

Runtime/code target:

- `AsrModelCatalog` lists only Zipformer bundle-backed options.
- `AsrConfig.ModelConfig` no longer exposes raw legacy ASR fields or `isLegacyAssetBacked()`.
- `ModelPathResolver` resolves only bundle-backed ASR models.
- Documentation no longer presents `vietasr-finetune` as a packaged, supported, or legacy fallback ASR family.
- `rg "vietasr|finetune"` has no active-code or active-doc references, except historical plan files if intentionally left untouched.
- Zipformer FP32 Android manifest has `model_name = "zipformer/fp32"`, `model_variant = "fp32"`, and `asset_namespace = "models/asr/zipformer/fp32"`.
- `modelassets` contains VPCD variants in the same family folder: `vpcd/vpcd_balanced` for the CPU-safe baseline and `vpcd/qnn_fixed_1024x128` for the staged QNN candidate.
- `python-model-test` has a sync command that copies known bundle variants into the correct BKMeeting asset pack and validates manifest namespace consistency.

## Task 1: Lock Catalog Behavior With Tests

**Files:**

- Create/modify: `app/src/test/java/com/navis/bkacs/asr/catalog/AsrModelCatalogTest.java`
- Modify after red: `app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`

- [x] **Step 1: Write failing catalog test**

Assert:

```java
List<AsrModelCatalog.ModelOption> options = AsrModelCatalog.all();
Assert.assertEquals(2, options.size());
Assert.assertEquals("zipformer/fp32", options.get(0).name);
Assert.assertEquals("zipformer/qnn_u16u8", options.get(1).name);
for (AsrModelCatalog.ModelOption option : options) {
    Assert.assertFalse(option.name.contains("vietasr"));
    Assert.assertTrue(option.config.isBundleBacked());
}
```

Expected before implementation: test fails because the catalog still includes `vietasr-finetune/fp32` and `vietasr-finetune/int8`.

- [x] **Step 2: Run focused test to verify red**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.catalog.AsrModelCatalogTest" --no-daemon
```

Expected: FAIL due catalog size/name mismatch.

- [x] **Step 3: Remove `vietasr-finetune` options**

Delete the two `ModelOption` entries for:

```text
vietasr-finetune/fp32
vietasr-finetune/int8
```

Expected: catalog exposes only the two bundle-backed Zipformer options.

- [x] **Step 4: Run focused test to verify green**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.catalog.AsrModelCatalogTest" --no-daemon
```

Expected: PASS.

## Task 2: Remove Legacy Raw ASR Config And Resolver Path

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/RecognitionSessionConfigTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/storage/ModelPathResolverJavaTest.java`

- [x] **Step 1: Update tests to expect bundle-only ASR model config**

Change tests so custom model configs use the bundle constructor:

```java
new AsrConfig.ModelConfig(
        "custom/model",
        "models/asr/custom/fp32",
        "bundle_manifest.json",
        "models/asr/custom/fp32"
)
```

Remove assertions for:

```text
assetsModelDir
encoderFileName
decoderFileName
joinerFileName
tokensFileName
isLegacyAssetBacked()
ModelPathResolver.buildAssetPath(...)
```

Expected before implementation: compile/test failure because production still exposes legacy API and tests have shifted to bundle-only expectations.

- [x] **Step 2: Run focused config/resolver tests**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.RecognitionSessionConfigTest" --tests "com.navis.bkacs.asr.storage.ModelPathResolverJavaTest" --no-daemon
```

Expected: FAIL until production is simplified.

- [x] **Step 3: Simplify `AsrConfig.ModelConfig`**

Keep only:

```java
modelName
assetsBundleDir
bundleManifestFileName
localModelSubdir
isBundleBacked()
```

Remove the raw legacy constructor and fields.

Expected: no public API remains for raw ASR asset layouts.

- [x] **Step 4: Simplify `ModelPathResolver`**

Remove raw asset copy behavior and keep only bundle resolution.

When config is not bundle-backed, throw:

```text
ASR model config must be bundle-backed
```

Expected: ASR path resolution is entirely manifest-driven.

- [x] **Step 5: Run focused config/resolver tests**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.RecognitionSessionConfigTest" --tests "com.navis.bkacs.asr.storage.ModelPathResolverJavaTest" --no-daemon
```

Expected: PASS.

## Task 3: Delete VietASR Packaged Assets

**Files:**

- Delete: `modelassets/src/main/assets/models/asr/vietasr-finetune/`

- [x] **Step 1: Verify deletion target**

Resolve the full path and confirm it is under:

```text
D:\DS-AI\BKMeeting-Research\BKMeeting\modelassets\src\main\assets\models\asr
```

Expected: path safety check passes.

- [x] **Step 2: Delete the directory**

```powershell
Remove-Item -LiteralPath modelassets\src\main\assets\models\asr\vietasr-finetune -Recurse -Force
```

Expected: `Test-Path modelassets\src\main\assets\models\asr\vietasr-finetune` returns `False`.

- [x] **Step 3: Verify remaining ASR assets**

```powershell
Get-ChildItem -Path modelassets\src\main\assets\models\asr -Directory
```

Expected: only `zipformer` remains.

## Task 4: Update Docs And Remove Active References

**Files:**

- Modify: `README.md`
- Modify: `modelassets/README.md`
- Modify: `docs/asr-postprocess-design.md`
- Modify: `docs/plans/2026-05-09-asr-vpcd-qnn-npu-runtime-fallback.md`
- Modify if needed: `docs/plans/2026-05-10-qnn-runtime-package-device-validation.md`

- [x] **Step 1: Remove supported/legacy mentions from active docs**

Delete or rewrite references that describe:

```text
legacy fallback family: models/asr/vietasr-finetune/*
models/asr/vietasr-finetune/fp32
models/asr/vietasr-finetune/int8
Legacy raw fallback
```

Expected: active docs state that Zipformer bundle-backed models are the only ASR model assets in BKMeeting.

- [x] **Step 2: Leave old historical plans alone unless they confuse current work**

Historical plans may mention `vietasr-finetune` as past context. Do not spend time rewriting old completed plans unless they appear in current status or next-step guidance.

Expected: current docs are clean; old history can remain if clearly historical.

- [x] **Step 3: Search active references**

```powershell
rg -n "vietasr|finetune|legacy raw|Legacy raw|isLegacyAssetBacked|assetsModelDir|encoderFileName" README.md modelassets docs app\src
```

Expected: no active code or current-status doc references remain. Historical plan references may be reviewed case-by-case.

## Task 5: Add Modelassets Contract Audit And Fix Zipformer FP32 Manifest Drift

**Files:**

- Create: `app/src/test/java/com/navis/bkacs/modelbundle/ModelAssetsContractTest.java`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/fp32/bundle_manifest.json`

- [x] **Step 1: Write failing modelassets audit test**

Assert that baseline bundles have matching manifest namespaces and complete artifacts:

```text
models/asr/zipformer/fp32 -> asset_namespace models/asr/zipformer/fp32
models/asr/zipformer/qnn_u16u8 -> asset_namespace models/asr/zipformer/qnn_u16u8
models/punctuation/vpcd/vpcd_balanced -> asset_namespace models/punctuation/vpcd/vpcd_balanced
models/punctuation/vpcd/qnn_fixed_1024x128 -> asset_namespace models/punctuation/vpcd/qnn_fixed_1024x128
```

Also assert:

```text
zipformer/fp32 model_name == zipformer/fp32
zipformer/fp32 model_variant == fp32
models/punctuation/vpcd contains exactly vpcd_balanced and qnn_fixed_1024x128
```

Expected before implementation: FAIL because Zipformer FP32 manifest has `bundle-fp32` drift and the VPCD bundle layout is not normalized.

- [x] **Step 2: Patch Zipformer FP32 manifest drift**

Update:

```json
"model_name": "zipformer/fp32",
"model_variant": "fp32",
"asset_namespace": "models/asr/zipformer/fp32"
```

Expected: the FP32 bundle metadata matches its Android namespace.

- [x] **Step 3: Run focused audit test**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.modelbundle.ModelAssetsContractTest" --no-daemon
```

Expected after Task 6 move is complete: PASS.

## Task 6: Normalize VPCD Variants Inside modelassets

**Files:**

- Move/create: `modelassets/src/main/assets/models/punctuation/vpcd/vpcd_balanced/`
- Move/create: `modelassets/src/main/assets/models/punctuation/vpcd/qnn_fixed_1024x128/`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- Modify: `modelassets/README.md`
- Modify: `docs/qnn-device-validation.md`
- Modify: `docs/qnn-runtime-build.md`

- [x] **Step 1: Move dynamic VPCD baseline into an explicit variant folder**

```text
modelassets/src/main/assets/models/punctuation/vpcd/
```

to:

```text
modelassets/src/main/assets/models/punctuation/vpcd/vpcd_balanced/
```

Expected: the dynamic CPU-safe bundle declares `asset_namespace = models/punctuation/vpcd/vpcd_balanced`.

- [x] **Step 2: Keep fixed-shape QNN candidate as a sibling variant**

Use:

```text
modelassets/src/main/assets/models/punctuation/vpcd/qnn_fixed_1024x128
```

Expected: the fixed-shape candidate declares `asset_namespace = models/punctuation/vpcd/qnn_fixed_1024x128` and remains available for the next QNN runtime validation phase.

- [x] **Step 3: Update Android punctuation defaults and catalog**

Expected: `PostProcessConfig` defaults to `models/punctuation/vpcd/vpcd_balanced`, while `PunctuationModelCatalog` lists both VPCD variants.

- [x] **Step 4: Update docs to match the single-pack sibling layout**

Expected: active docs describe `punctuation/vpcd/vpcd_balanced` and `punctuation/vpcd/qnn_fixed_1024x128` under `modelassets`, mirroring the Zipformer `fp32`/`qnn_u16u8` structure.

## Task 7: Normalize Python Bundle Naming And Add BKMeeting Sync Command

**Files:**

- Modify: `../python-model-test/README.md`
- Modify if needed: `../python-model-test/src/model_bundle/projects/zipformer.py`
- Create: `../python-model-test/src/tools/sync_android_bundle.py`
- Create: `../python-model-test/test/test_sync_android_bundle.py`

- [x] **Step 1: Verify Zipformer FP32 default naming**

Expected source defaults:

```text
default_output_dir = build/model_bundle/zipformer/fp32
default_asset_namespace = models/asr/zipformer/fp32
default_variant = fp32
manifest.model_name = zipformer/fp32
```

- [x] **Step 2: Add sync/handoff command**

Command shape:

```powershell
python -m tools.sync_android_bundle --project zipformer --variant fp32 --bkmeeting-root ../BKMeeting
python -m tools.sync_android_bundle --project zipformer --variant qnn_u16u8 --bkmeeting-root ../BKMeeting
python -m tools.sync_android_bundle --project vpcd --variant vpcd_balanced --bkmeeting-root ../BKMeeting
python -m tools.sync_android_bundle --project vpcd --variant qnn_fixed_1024x128 --bkmeeting-root ../BKMeeting
```

Expected: command copies known bundle files into the right BKMeeting asset pack and patches/validates `asset_namespace`.

- [x] **Step 3: Add pytest coverage**

Cover:

```text
zipformer fp32 maps to BKMeeting/modelassets/.../models/asr/zipformer/fp32
zipformer qnn_u16u8 maps to BKMeeting/modelassets/.../models/asr/zipformer/qnn_u16u8
vpcd vpcd_balanced maps to BKMeeting/modelassets/.../models/punctuation/vpcd/vpcd_balanced
vpcd qnn_fixed_1024x128 maps to BKMeeting/modelassets/.../models/punctuation/vpcd/qnn_fixed_1024x128
manifest asset_namespace is patched to the target namespace
```

Expected: sync command is safe to use instead of manual copy.

## Task 8: Verification

**Files:**

- No additional source files unless verification reveals failures.

- [x] **Step 1: Run unit tests**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Expected: PASS.

- [x] **Step 2: Compile Android instrumentation tests**

```powershell
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Expected: PASS.

- [x] **Step 3: Build debug APK**

```powershell
.\gradlew.bat :app:assembleDebug --no-daemon
```

Expected: PASS and debug packaging no longer includes `models/asr/vietasr-finetune`.

- [x] **Step 4: Inspect debug APK VPCD variant packaging**

```powershell
& 'D:\dev\jdk-21\bin\jar.exe' tf app\build\outputs\apk\debug\app-debug.apk | Select-String 'assets/models/punctuation/vpcd/(vpcd_balanced|qnn_fixed_1024x128)/bundle_manifest.json'
```

Expected: the debug APK contains both `vpcd_balanced/bundle_manifest.json` and `qnn_fixed_1024x128/bundle_manifest.json`.

- [x] **Step 5: Run Python tests**

```powershell
& 'D:\Anaconda\envs\speech2text\python.exe' -m pytest test -q
```

Expected: PASS from `../python-model-test`.

- [x] **Step 6: Run final reference search**

```powershell
rg -n "vietasr|finetune|isLegacyAssetBacked|assetsModelDir|encoderFileName|decoderFileName|joinerFileName" app\src README.md modelassets docs\asr-postprocess-design.md docs\qnn-device-validation.md docs\qnn-runtime-build.md docs\plans\2026-05-09-asr-vpcd-qnn-npu-runtime-fallback.md docs\plans\2026-05-10-qnn-runtime-package-device-validation.md
```

Expected: no output.

- [x] **Step 7: Check whitespace**

```powershell
git diff --check
```

Expected: exit code `0`.

## Acceptance Criteria

- `modelassets/src/main/assets/models/asr/vietasr-finetune/` no longer exists.
- `AsrModelCatalog` exposes only `zipformer/fp32` and `zipformer/qnn_u16u8`.
- `AsrConfig.ModelConfig` supports only bundle-backed ASR model configuration.
- `ModelPathResolver` resolves ASR models only through `ModelBundleAssetResolver`.
- Current README/docs no longer describe `vietasr-finetune` as supported, packaged, or legacy fallback.
- Unit tests pass.
- Android debug APK builds.
- Android instrumentation test APK compiles.
- Active code/current docs have no `vietasr`/`finetune` references.
- Zipformer FP32 Android manifest no longer has `bundle-fp32` namespace drift.
- `modelassets/src/main/assets/models/punctuation/vpcd/` contains exactly `vpcd_balanced/` and `qnn_fixed_1024x128/`.
- Active docs describe the VPCD sibling layout under `modelassets`.
- `python-model-test` has a tested BKMeeting sync/handoff command for active bundle variants.
