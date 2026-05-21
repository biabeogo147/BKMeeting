# AI Hub Precompiled ONNX Android Integration Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Integrate the Qualcomm AI Hub `precompiled_qnn_onnx` artifacts produced in `python-model-test` into BKMeeting's Android asset and runtime flow without changing the app's ONNX Runtime boundary. The output of this plan is a reproducible Android-ready bundle lane for both `zipformer` and `vpcd`, staged beside the current CPU and QDQ lanes, with runtime capability detection and local packaging validation updated accordingly.

**Architecture:** Keep the existing manifest-driven `modelassets` contract and the existing ORT + QNN runtime package. Add one Python-owned synthesis step that turns a Step 5 AI Hub deployment package into an Android-ready bundle with stable BKMeeting artifact keys, then sync that bundle into new Android namespaces. On Android, extend bundle metadata parsing, provider assignment, and typed input handling so the current runtime can recognize and load precompiled ONNX bundles while leaving the existing QDQ lane intact.

**Tech Stack:** Python 3, `python-model-test/src/aihub`, `tools.sync_android_bundle`, Android Java, ONNX Runtime Android, ONNX Runtime QNN EP, Play Asset Delivery `modelassets`, JUnit4, Android instrumentation tests, existing BKMeeting QNN runtime packaging scripts

---

## Current Starting Point

What is already true as of 2026-05-20:

- Step 5 deployment packaging already exists in `python-model-test`.
- Real deployment packages already exist at:
  - `python-model-test/build/aihub/deploy/zipformer/20260519-6pm/`
  - `python-model-test/build/aihub/deploy/vpcd/20260519-6pm/`
- Each deployment package already contains:
  - `deployment_manifest.json`
  - `io_contract.json`
  - `deploy_notes.md`
  - `download/`
  - `evidence/`
- The downloaded AI Hub artifact zip is not a single self-contained `.onnx` file. The actual payload is:
  - `model.onnx`
  - `model.bin`
- `model.bin` is required external data for the compiled ONNX graph and must stay beside the ONNX model on device.
- BKMeeting already has a working ORT + QNN runtime packaging lane:
  - `tools/qnn/build-ort-android-qnn.ps1`
  - `tools/qnn/package-ort-android-qnn-aar.ps1`
  - `tools/qnn/stage-qairt-runtime.ps1`
  - `app/libs/onnxruntime-release.aar`
  - `app/src/main/jniLibs/arm64-v8a/`
- BKMeeting already has one shared manifest-driven Android bundle runtime through:
  - `app/src/main/java/com/navis/bkacs/modelbundle/`
  - `modelassets/src/main/assets/models/...`
- The current Android QNN selection logic only recognizes the retained QDQ lanes:
  - `models/asr/zipformer/qnn_u16u8`
  - `models/punctuation/vpcd/qnn_fixed_1024x128`
- The current Python handoff CLI still treats AI Hub artifacts as out-of-band evidence. It does not yet synthesize Android-ready bundles from the Step 5 deployment packages.

## Scope Lock

In scope:

- synthesize Android-ready AI Hub bundles from the Step 5 deployment packages
- introduce stable Android namespaces for the precompiled ONNX lane
- sync those bundles into BKMeeting `modelassets`
- extend Android catalog, capability detection, and session loading for the precompiled lane
- expose `io_contract.json` to Android runtime code where typed inputs matter
- verify packaging, unit tests, and asset-pack build behavior with the new lane
- document the handoff and runtime expectations in both repos

Out of scope:

- recompiling on AI Hub
- replacing the existing ORT + QNN runtime package scripts
- removing the current QDQ lanes
- switching BKMeeting default runtime to the precompiled lane
- claiming physical Snapdragon HTP success for the new lane without a separate validation pass
- rewriting the app around direct QAIRT or AI Engine Direct

## Canonical Decisions

Lock these before implementation:

- New Android namespaces are:
  - `models/asr/zipformer/precompiled_qnn_onnx`
  - `models/punctuation/vpcd/precompiled_qnn_onnx`
- The new Python-side bundle variants use the same readable name:
  - `zipformer/precompiled_qnn_onnx`
  - `vpcd/precompiled_qnn_onnx`
- `python-model-test` owns the conversion from Step 5 deployment package to Android-ready bundle.
- `tools.sync_android_bundle` stays a generic bundle copier. AI Hub-specific transformation logic belongs under `src/aihub/`, not under `src/tools/`.
- `bundle_manifest.json` remains the only Android entrypoint.
- Existing Android artifact keys stay stable:
  - `zipformer`: `encoder`, `decoder`, `joiner`, `tokens`
  - `vpcd`: `model`, `tokenizer_encode`, `tokenizer_decode`, `tokenizer_to_model_id_map`, `model_to_tokenizer_id_map`
- The compiled ONNX external data file keeps the basename `model.bin` unless the ONNX file itself is rewritten to point somewhere else.
- The compiled ONNX file may be renamed to fit the existing Android-facing artifact role:
  - `zipformer`: compiled encoder can ship as `encoder.onnx`
  - `vpcd`: compiled model can ship as `model.mobile.onnx`
- `io_contract.json` must be copied into the Android bundle and surfaced through the runtime contract instead of being implicit.
- The existing runtime package is reused:
  - custom ORT AAR remains required
  - staged QAIRT / QNN native libraries remain required
- The precompiled lane is staged beside the existing lanes, not promoted over them:
  - `zipformer/fp32` remains default ASR
  - `vpcd/vpcd_balanced` remains default punctuation

## Android-Ready Bundle Contract

Step 6 should not ask BKMeeting to read the raw Step 5 deployment package directly.

Instead, `python-model-test` should materialize a bundle-shaped directory that BKMeeting can sync and load like any other manifest-driven model bundle.

### Required flat bundle layout

The synthesized bundle root should stay flat because the existing manifest round-trip strips paths down to basenames.

Zipformer expected bundle contents:

- `bundle_manifest.json`
- `encoder.onnx`
- `model.bin`
- `decoder.onnx`
- `joiner.onnx`
- `tokens.txt`
- `io_contract.json`
- optional retained fixtures copied from the CPU bundle:
  - `sample_manifest.jsonl`
  - `expected_outputs.jsonl`

VPCD expected bundle contents:

- `bundle_manifest.json`
- `model.mobile.onnx`
- `model.bin`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`
- `io_contract.json`
- optional retained fixtures copied from the CPU bundle:
  - `golden_samples.jsonl`

### Manifest rules

The synthesized manifest should:

- keep `runtime_kind = onnx`
- keep the stable Android-facing artifact keys listed above
- add extra artifact keys where needed so Android contract tests can verify every required file is packaged, for example:
  - `encoder_external_data`
  - `model_external_data`
  - `io_contract`
- keep `metadata.quantization` and any useful source metadata carried over from the source bundle
- add a new `metadata.aihub` block that records:
  - `run_label`
  - `target_runtime = precompiled_qnn_onnx`
  - `device_name`
  - `qairt_version`
  - `target_model_id`
  - `io_contract_artifact = io_contract`
  - `components`
    - `zipformer.encoder.target_runtime = precompiled_qnn_onnx`
    - `zipformer.decoder.target_runtime = cpu_onnx`
    - `zipformer.joiner.target_runtime = cpu_onnx`
    - `vpcd.model.target_runtime = precompiled_qnn_onnx`
    - `vpcd.tokenizer_encode.target_runtime = cpu_onnx`
    - `vpcd.tokenizer_decode.target_runtime = cpu_onnx`

### Runtime contract rules

- Android must load the compiled ONNX file through the same bundle artifact key used today.
- Android must keep `model.bin` beside the compiled ONNX file in app-local storage.
- Android must treat `io_contract.json` as the source of truth for dtype overrides such as `truncate_64bit_io`.
- The new precompiled lane must be recognized as QNN-capable without pretending it is just another QDQ fixed-shape lane.

## Planned File Map

### Python-side synthesis and sync

- Create: `python-model-test/src/aihub/android_bundle.py`
- Create: `python-model-test/test/test_aihub_android_bundle.py`
- Modify: `python-model-test/src/tools/sync_android_bundle.py`
- Modify: `python-model-test/test/test_sync_android_bundle.py`
- Modify: `python-model-test/docs/workflows/android-handoff.md`
- Modify: `python-model-test/docs/workflows/aihub-deployment.md`

### BKMeeting asset contract and runtime metadata

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleManifest.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundlePaths.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolver.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/AiHubIoContract.java`
- Modify if needed: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleManifestTest.java`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelAssetsContractTest.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/AiHubIoContractTest.java`

### BKMeeting catalog and provider selection

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/ModelBundleQnnCapability.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/AsrProviderAssignment.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/PunctuationProviderAssignment.java`
- Modify: corresponding catalog and runtime tests

### BKMeeting path resolution and session loading

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`
- Modify if needed: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/decoder/ZipformerEncoderInputPreparer.java`
- Modify if needed: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: corresponding unit tests

### BKMeeting staged assets and docs

- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/...`
- Create: `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/...`
- Modify: `bkmeeting/modelassets/README.md`
- Modify: `bkmeeting/docs/qnn/playbook.md`
- Modify: `bkmeeting/README.md`

## Success Gates

Do not call Step 6 complete until all of these are true:

- `python-model-test` can materialize an Android-ready AI Hub bundle from each Step 5 deployment package without reopening AI Hub.
- the synthesized bundle contains both the compiled ONNX file and its required `model.bin`
- `tools.sync_android_bundle` can sync the new `precompiled_qnn_onnx` variants into BKMeeting
- BKMeeting `modelassets` contains the two new namespaces with manifests that pass contract tests
- Android runtime code can resolve `io_contract.json` locally from the bundle
- `AsrProviderAssignment` recognizes `models/asr/zipformer/precompiled_qnn_onnx` as a QNN-capable encoder-first lane
- `PunctuationProviderAssignment` recognizes `models/punctuation/vpcd/precompiled_qnn_onnx` as a QNN-capable model-session lane
- existing QDQ lanes still pass their current tests
- `:app:verifyQnnRuntimePackageInputs`, `:app:testDebugUnitTest`, `:app:assembleDebug`, and `:app:bundleDebug` all pass
- docs explain that Step 6 integrates the precompiled lane into Android packaging, but does not by itself prove final Snapdragon HTP success

## Task 1: Materialize Android-Ready AI Hub Bundles In `python-model-test`

**Files:**

- Create: `python-model-test/src/aihub/android_bundle.py`
- Create: `python-model-test/test/test_aihub_android_bundle.py`

- [ ] **Step 1: Write failing tests for deployment-package-to-bundle synthesis**

Cover at least:

- reading `deployment_manifest.json` and `io_contract.json`
- extracting the compiled artifact zip
- verifying the extracted payload contains exactly one compiled ONNX file plus `model.bin`
- copying CPU-side companion artifacts from the source bundle
- preserving `model.bin` basename in the synthesized bundle root
- writing a synthesized `bundle_manifest.json` with `metadata.aihub`

- [ ] **Step 2: Run the new Python tests and confirm failure**

Run:

```bash
pytest python-model-test/test/test_aihub_android_bundle.py -v
```

Expected: FAIL because the synthesis module does not exist yet.

- [ ] **Step 3: Implement `src/aihub/android_bundle.py`**

Requirements:

- accept a Step 5 deployment package as the only compiled-model input
- treat the deployment package as immutable evidence
- flatten the output bundle into one directory
- keep the existing Android artifact roles stable
- keep `model.bin` adjacent to the compiled ONNX file
- include `io_contract.json` in the output bundle
- carry forward useful metadata from the source bundle and deployment package

- [ ] **Step 4: Re-run the focused Python tests**

Run:

```bash
pytest python-model-test/test/test_aihub_android_bundle.py -v
```

Expected: PASS.

## Task 2: Extend Generic Bundle Sync For The New Precompiled Variants

**Files:**

- Modify: `python-model-test/src/tools/sync_android_bundle.py`
- Modify: `python-model-test/test/test_sync_android_bundle.py`
- Modify: `python-model-test/docs/workflows/android-handoff.md`

- [ ] **Step 1: Add failing sync tests for `precompiled_qnn_onnx` variants**

Cover at least:

- `zipformer/precompiled_qnn_onnx`
- `vpcd/precompiled_qnn_onnx`
- target namespace rewrite
- overwrite behavior
- manifest `model_name`, `model_variant`, and `asset_namespace` patching

- [ ] **Step 2: Run the focused sync tests and confirm failure**

Run:

```bash
pytest python-model-test/test/test_sync_android_bundle.py -k precompiled_qnn_onnx -v
```

Expected: FAIL because the target mapping does not exist yet.

- [ ] **Step 3: Implement the new target mapping**

Rules:

- keep AI Hub-specific transformation logic out of `src/tools`
- let sync keep doing one thing: copy a ready bundle into the right BKMeeting namespace
- register:
  - `models/asr/zipformer/precompiled_qnn_onnx`
  - `models/punctuation/vpcd/precompiled_qnn_onnx`

- [ ] **Step 4: Update the handoff docs**

Document:

- the new synthesis step
- the new sync commands
- the fact that `io_contract.json` and `model.bin` are now part of the Android handoff payload

- [ ] **Step 5: Re-run the focused sync tests**

Run:

```bash
pytest python-model-test/test/test_sync_android_bundle.py -k precompiled_qnn_onnx -v
```

Expected: PASS.

## Task 3: Stage The New Namespaces Into BKMeeting `modelassets`

**Files:**

- Create: `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/...`
- Create: `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/...`
- Modify: `bkmeeting/modelassets/README.md`
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelAssetsContractTest.java`

- [ ] **Step 1: Materialize the two new Python bundles from the real Step 5 packages**

Suggested inputs:

- `python-model-test/build/aihub/deploy/zipformer/20260519-6pm/`
- `python-model-test/build/aihub/deploy/vpcd/20260519-6pm/`

Expected output roots:

- `python-model-test/build/aihub/android_bundle/zipformer/20260519-6pm/`
- `python-model-test/build/aihub/android_bundle/vpcd/20260519-6pm/`

- [ ] **Step 2: Sync both bundles into BKMeeting**

Suggested commands:

```bash
python -m tools.sync_android_bundle --project zipformer --variant precompiled_qnn_onnx --source-bundle <ZIPFORMER_ANDROID_BUNDLE> --bkmeeting-root ../bkmeeting --overwrite
python -m tools.sync_android_bundle --project vpcd --variant precompiled_qnn_onnx --source-bundle <VPCD_ANDROID_BUNDLE> --bkmeeting-root ../bkmeeting --overwrite
```

- [ ] **Step 3: Update `ModelAssetsContractTest` for the new active directories**

Cover at least:

- the new directory names are present under:
  - `models/asr/zipformer`
  - `models/punctuation/vpcd`
- every artifact declared in the new manifests exists on disk
- the new manifests carry the expected namespace and readable variant name

- [ ] **Step 4: Update `modelassets/README.md`**

Document:

- the new namespaces
- which file is the compiled model
- why `model.bin` is required
- that the precompiled lane is staged and selectable, not default

- [ ] **Step 5: Run the focused asset contract test**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.modelbundle.ModelAssetsContractTest" --no-daemon
```

Expected: PASS.

## Task 4: Expose `io_contract.json` And AI Hub Metadata To Android Runtime Code

**Files:**

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleManifest.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundlePaths.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolver.java`
- Create: `bkmeeting/app/src/main/java/com/navis/bkacs/modelbundle/AiHubIoContract.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- Create: `bkmeeting/app/src/test/java/com/navis/bkacs/modelbundle/AiHubIoContractTest.java`

- [ ] **Step 1: Write failing JVM tests for AI Hub metadata and `io_contract` resolution**

Cover at least:

- parsing `metadata.aihub`
- resolving the local path for the `io_contract` artifact
- keeping extra artifact keys available without breaking current required artifact lookups
- preserving current CPU and QDQ manifests

- [ ] **Step 2: Run the focused JVM tests and confirm failure**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.modelbundle.*" --no-daemon
```

Expected: FAIL because the bundle runtime does not currently surface `io_contract.json`.

- [ ] **Step 3: Implement the Android-side contract support**

Requirements:

- keep manifest parsing backwards-compatible
- make `io_contract.json` available from local staged files
- add a small typed parser for:
  - input names
  - input dtypes
  - output names
  - output dtypes
  - `special_handling`
- do not require existing CPU or QDQ manifests to carry AI Hub metadata

- [ ] **Step 4: Re-run the focused JVM tests**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.modelbundle.*" --no-daemon
```

Expected: PASS.

## Task 5: Recognize And Route The Precompiled Lane In Android Catalogs And Provider Assignment

**Files:**

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/ModelBundleQnnCapability.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/AsrProviderAssignment.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/PunctuationProviderAssignment.java`
- Modify: corresponding tests

- [ ] **Step 1: Write failing catalog and provider-assignment tests**

Cover at least:

- new catalog entries for:
  - `zipformer/precompiled_qnn_onnx`
  - `tourmii/vietnamese-punc-cap-denorm-v1` on `models/punctuation/vpcd/precompiled_qnn_onnx`
- precompiled ASR manifest is recognized as encoder-QNN-capable
- precompiled VPCD manifest is recognized as model-session-QNN-capable
- old QDQ lane detection still works unchanged

- [ ] **Step 2: Run the focused JVM tests and confirm failure**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.catalog.AsrModelCatalogTest" --tests "com.navis.bkacs.postprocess.catalog.PunctuationModelCatalogTest" --tests "com.navis.bkacs.runtime.AsrProviderAssignmentTest" --tests "com.navis.bkacs.runtime.PunctuationProviderAssignmentTest" --no-daemon
```

Expected: FAIL because the new lane is not registered yet.

- [ ] **Step 3: Implement capability detection and catalog exposure**

Rules:

- keep the current QDQ checks intact
- add a second explicit path keyed off `metadata.aihub`
- do not depend on `modelName.contains("qnn_u16u8")`
- keep the precompiled lane non-default

- [ ] **Step 4: Re-run the focused JVM tests**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.catalog.AsrModelCatalogTest" --tests "com.navis.bkacs.postprocess.catalog.PunctuationModelCatalogTest" --tests "com.navis.bkacs.runtime.AsrProviderAssignmentTest" --tests "com.navis.bkacs.runtime.PunctuationProviderAssignmentTest" --no-daemon
```

Expected: PASS.

## Task 6: Load The Precompiled Artifacts Through The Existing Session Managers

**Files:**

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`
- Modify if needed: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/decoder/ZipformerEncoderInputPreparer.java`
- Modify if needed: `bkmeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: related unit tests

- [ ] **Step 1: Write failing tests for typed input handling on the precompiled lane**

Cover at least:

- ASR uses the compiled encoder bundle artifact while keeping decoder and joiner on CPU
- VPCD uses the compiled model bundle artifact while keeping tokenizer sessions on CPU
- integer tensors are downcast to `int32` when `io_contract.json` declares `truncate_64bit_io`
- current CPU and QDQ input preparation still behaves the same

- [ ] **Step 2: Run the focused session and inference tests**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.model.*" --tests "com.navis.bkacs.asr.decoder.*" --tests "com.navis.bkacs.postprocess.model.*" --no-daemon
```

Expected: FAIL because the session and input builders do not yet read `io_contract.json`.

- [ ] **Step 3: Implement the runtime loading changes**

Requirements:

- load the compiled ONNX artifact through the same artifact role already used by the runtime
- rely on ORT local-file loading so the adjacent `model.bin` is visible
- keep decoder, joiner, and tokenizer sessions on CPU in the first slice
- use `AiHubIoContract` only where dtype overrides are actually needed
- keep current non-AI-Hub code paths simple

- [ ] **Step 4: Re-run the focused tests**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.asr.model.*" --tests "com.navis.bkacs.asr.decoder.*" --tests "com.navis.bkacs.postprocess.model.*" --no-daemon
```

Expected: PASS.

## Task 7: Final Verification And Documentation

**Files:**

- Modify: `python-model-test/docs/workflows/android-handoff.md`
- Modify: `python-model-test/docs/workflows/aihub-deployment.md`
- Modify: `bkmeeting/docs/qnn/playbook.md`
- Modify: `bkmeeting/modelassets/README.md`
- Modify if needed: `bkmeeting/README.md`

- [ ] **Step 1: Record the new handoff commands and namespace expectations**

Document at least:

- how to synthesize the Android-ready bundle from Step 5 output
- how to sync it into BKMeeting
- what files must appear in the final asset namespace
- that `model.bin` must stay beside the ONNX file
- that physical Snapdragon proof is still a separate validation step

- [ ] **Step 2: Run the Python verification sweep**

Run:

```bash
pytest python-model-test/test/test_aihub_android_bundle.py -v
pytest python-model-test/test/test_sync_android_bundle.py -k precompiled_qnn_onnx -v
```

Expected: PASS.

- [ ] **Step 3: Run the BKMeeting local verification sweep**

Run:

```bash
cd bkmeeting
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
.\gradlew.bat :app:bundleDebug --no-daemon
```

Expected: PASS.

- [ ] **Step 4: Optionally rerun targeted instrumentation smoke with the new namespaces**

Only if local packaging is green and a device or emulator session is already prepared:

```bash
cd bkmeeting
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest --no-daemon
```

Interpretation:

- this proves the new bundle lane is wired into the Android asset/runtime surface
- it does not by itself prove real QNN HTP execution on Snapdragon

## Acceptance Criteria

- `python-model-test` has one deterministic AI Hub Android-bundle synthesis path under `src/aihub/`
- the synthesized bundle root contains the compiled ONNX file, `model.bin`, `io_contract.json`, and CPU-side companion artifacts
- `tools.sync_android_bundle` supports the readable `precompiled_qnn_onnx` variants for both projects
- BKMeeting `modelassets` contains:
  - `models/asr/zipformer/precompiled_qnn_onnx`
  - `models/punctuation/vpcd/precompiled_qnn_onnx`
- `ModelAssetsContractTest` validates the new namespaces and manifests
- Android runtime code can find and parse the bundled `io_contract.json`
- provider assignment recognizes the precompiled lane without breaking the existing QDQ lane
- local Gradle validation tasks pass with the new assets present
- docs clearly separate:
  - Step 5 deployment packaging
  - Step 6 Android integration and packaging
  - later device-validation work

## Recommended Execution Order

1. Materialize Android-ready bundles from the existing Step 5 deployment packages.
2. Extend the generic sync CLI for the new readable variants.
3. Stage the new namespaces into BKMeeting `modelassets`.
4. Expose `io_contract.json` and AI Hub metadata to Android runtime code.
5. Register the new lane in catalogs and provider assignment.
6. Update session loading and typed input handling where required.
7. Run the full local verification sweep and update the docs.

## Notes For The Implementer

- Prefer using the real Step 5 packages from `20260519-6pm` during the first implementation slice. They already freeze the target model ids and the compiled artifact format that Android must consume.
- Do not rename `model.bin` unless you also rewrite the compiled ONNX external-data references.
- Keep the Android-facing lane readable. Avoid carrying `option1` or `step5` into public namespace names, manifest keys, or catalog labels.
- Reuse the existing BKMeeting ORT + QNN runtime package. Step 6 is about integrating the AI Hub-produced compiled model into that package, not replacing it.
- If local verification passes but strict Snapdragon HTP still fails later, treat that as follow-up runtime validation work rather than evidence that the Step 6 integration contract was wrong.
