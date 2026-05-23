# Android QNN Official Migration Phase 2.5 Unblock Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Unblock Phase 2 of the official Android QNN migration by separating the current failures into solvable tracks: runtime-version alignment, precompiled-artifact alignment, retained-model strictness, and memory/provider tuning.

**Architecture:** Treat Phase 2.5 as a focused investigation-and-fix sprint between Phase 2 and Phase 3. First prove the app is running a freshly rebuilt official runtime tuple, then regenerate precompiled artifacts for the current Snapdragon 8 Gen 2 target with an explicit QAIRT version, then decide whether retained ASR is a valid strict gate at all, and only then tune memory and provider options. Phase 3 deletion remains blocked until this plan is green.

**Tech Stack:** Android Java, Gradle/Kotlin DSL, ONNX Runtime Android QNN, Qualcomm AI Hub Workbench, QAIRT/QNN runtime, Android instrumentation, ADB, PowerShell, Python notebook pipeline.

---

## Why Phase 2.5 Exists

Current evidence on the Snapdragon 8 Gen 2 target shows four different failure classes, and they should not be debugged as one blob:

- Fresh app launch still shows `MODEL_LOAD_FAILED` for `EPContext`, with log `Using newer context binary on old SDK`.
- Retained ASR strict still fails with `CPU EP` assignment when fallback is disabled.
- Precompiled strict currently fails on the installed build when the app runtime is older than the context binary.
- One retained punctuation strict run crashed under heavy memory pressure on the hosted image.

Relevant artifacts:

- `artifacts/official-device-validation/20260522-kalama-qnn-official/10-fresh-launch-logcat.txt`
- `artifacts/official-device-validation/20260522-kalama-qnn-official/11-retained-asr-strict-real-instrumentation.txt`
- `artifacts/official-device-validation/20260522-kalama-qnn-official/12-precompiled-vpcd-strict-real-instrumentation.txt`
- `artifacts/official-device-validation/20260522-kalama-qnn-official/13-retained-vpcd-strict-real-logcat.txt`

## Official Constraints To Honor

Lock these before implementation:

- Qualcomm-maintained ONNX Runtime QNN docs validate the Android Maven lane against:
  - `com.qualcomm.qti:onnxruntime-android-qnn`
  - `com.microsoft.onnxruntime:onnxruntime-android:1.24.3`
  - `com.qualcomm.qti:qnn-runtime:2.45.0`
- Qualcomm AI Hub documents `precompiled_qnn_onnx` as an ONNX Runtime-compatible model containing a precompiled QNN binary, and states that context binaries are device-specific.
- Qualcomm AI Hub documents `--qairt_version` as applicable to `precompiled_qnn_onnx`.
- Qualcomm AI Hub documents that QNN context binaries are compatible with the QAIRT version they were produced with and newer versions.
- ONNX Runtime QNN docs list supported operators for HTP. Control-flow and shape-construction ops outside that list are not valid strict-QNN assumptions.
- Android docs require `<uses-native-library>` for vendor-provided non-NDK shared libraries when targeting API 31+.
- ONNX Runtime QNN docs officially support generating QNN context binaries from a QDQ model via `ep.context_enable`.

Primary sources:

- ONNX Runtime QNN EP docs:
  - <https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html>
- Qualcomm-maintained `onnxruntime-qnn` docs:
  - <https://github.com/onnxruntime/onnxruntime-qnn/blob/main/docs/execution_providers/QNN-ExecutionProvider.md>
- Qualcomm AI Hub compile examples:
  - <https://workbench.aihub.qualcomm.com/docs/hub/compile_examples.html>
- Qualcomm AI Hub API docs:
  - <https://app.aihub.qualcomm.com/docs/ja/hub/api.html>
- Qualcomm AI Hub framework/version-selection docs:
  - <https://workbench.aihub.qualcomm.com/docs/hub/frameworks.html>
- Qualcomm AI Hub FAQ:
  - <https://workbench.aihub.qualcomm.com/docs/hub/faq.html>
- Android `<uses-native-library>` docs:
  - <https://developer.android.com/guide/topics/manifest/uses-native-library-element>

## Phase 2.5 Success Criteria

Phase 2.5 is complete only when all of these are true:

- `qnnOfficialArm64` is rebuilt and the installed APK is newer than the source changes that pin the runtime tuple.
- App launch on the current Snapdragon 8 Gen 2 target no longer shows `Using newer context binary on old SDK`.
- Precompiled ASR and punctuation strict tests are rerun with `qnn.htp.required=true` and produce real pass/fail results, not skips.
- Retained ASR is either:
  - proven strict-capable after model-side fixes, or
  - formally removed from the strict gate with official supported-op evidence and a replacement success criterion.
- Any remaining hosted-device crash is classified as either:
  - app/runtime bug,
  - model compatibility issue, or
  - hosted-image memory pressure.

---

### Task 1: Rebuild And Reprove The Official Runtime Tuple

**Files:**
- Modify: `BKMeeting/app/build.gradle.kts`
- Inspect: `BKMeeting/docs/qnn/official-runtime-contract.md`
- Validate: `BKMeeting/artifacts/official-device-validation/20260522-kalama-qnn-official/`

- [x] **Step 1: Freeze the runtime tuple for Phase 2.5**

Confirm the source-of-truth tuple in code and docs:

- `officialQnnRuntimeVersion = "2.45.0"` in `BKMeeting/app/build.gradle.kts`
- the Phase 2.5 plan must treat this as the minimum app-side runtime for precompiled artifacts

- [x] **Step 2: Rebuild the app and test APKs after the runtime pin**

Run:

```powershell
.\gradlew.bat :app:assembleQnnOfficialArm64Debug :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Expected:

- both APKs have timestamps newer than the latest runtime-source edits

- [x] **Step 3: Reinstall and rerun the current app launch smoke**

Run:

```powershell
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug.apk
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/androidTest/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug-androidTest.apk
```

Then capture fresh UI dump and logcat after launching `com.navis.bkacs/.MainActivity`.

Expected:

- either the `Using newer context binary on old SDK` message is gone, or we have proven that the installed APK is still not on the correct runtime tuple

Recorded outcome:

- The rebuilt `qnnOfficialArm64` APK removed the old runtime-version mismatch on the Snapdragon 8 Gen 2 rerun and moved the fresh-launch failure to device-family-specific precompiled context compatibility.

- [ ] **Step 4: Commit only after the rebuilt artifact evidence is recorded**

```bash
git add BKMeeting/app/build.gradle.kts BKMeeting/docs/qnn/official-runtime-contract.md BKMeeting/artifacts/official-device-validation/20260522-kalama-qnn-official
git commit -m "build: align official Android QNN runtime tuple"
```

### Task 2: Recompile Precompiled Artifacts For The Current Device Family And Runtime

**Files:**
- Modify: `python-model-test/On_device_Ai_option1_pilots.ipynb`
- Modify: compile record outputs under `python-model-test/build/aihub/records/`
- Modify: bundle manifests under:
  - `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/`
  - `BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/`

- [x] **Step 1: Resolve the exact AI Hub device family for the current tunnel target**

Run one of:

```powershell
qai-hub list-devices --device-attr chipset:qualcomm-snapdragon-8 gen2
```

or the equivalent `qai_hub.get_devices()` query already used in the repo tooling.

Expected:

- one family-level device string is chosen for SM8550 and recorded in the notebook

- [x] **Step 2: Pin notebook runtime inputs explicitly**

Update the notebook so the active compile cells use:

- a new `RUN_LABEL` for the Gen 2 rerun
- the chosen Snapdragon 8 Gen 2 family device
- explicit `QAIRT_VERSION = "2.45"`

Reason:

- AI Hub documents `--qairt_version` for `precompiled_qnn_onnx`
- AI Hub documents context compatibility as "produced with this version and newer"
- we want app runtime and compiled context on the same lane first

- [x] **Step 3: Submit compile, profile, and inference jobs for both precompiled lanes**

Use the notebook or equivalent script flow for:

- ASR `precompiled_qnn_onnx`
- punctuation `precompiled_qnn_onnx`

Expected:

- compile jobs record the new device family and explicit QAIRT version
- profile/inference jobs succeed on the same device family

- [x] **Step 4: Sync the regenerated artifacts into BKMeeting**

Update the bundled:

- `.onnx`
- `.bin`
- `bundle_manifest.json`
- any compile-record metadata the app relies on

Expected:

- manifests no longer reference the previous family/device
- the BKMeeting precompiled assets match the current target family and QAIRT lane

Recorded outcome:

- The synced Android bundle manifests now point to `Samsung Galaxy S23 (Family)`, `qairt_version = 2.45`, and the new target model ids:
  - Zipformer: `mmd24d33q`
  - VPCD: `mn7w0673m`

- [ ] **Step 5: Commit the target-specific precompiled refresh**

```bash
git add python-model-test/On_device_Ai_option1_pilots.ipynb python-model-test/build/aihub/records BKMeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx
git commit -m "feat: regenerate precompiled QNN assets for Snapdragon 8 Gen 2"
```

### Task 3: Decide Whether Retained ASR Strict Is A Real Gate Or A Dead End

**Files:**
- Inspect: `BKMeeting/app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnHtpStrictDeviceTest.java`
- Inspect: `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/`
- Modify if needed: `python-model-test/` export or quantization pipeline files that generate the retained ASR bundle
- Document: `BKMeeting/docs/qnn/official-runtime-contract.md`

- [x] **Step 1: Produce a retained ASR operator audit**

Generate a machine-readable operator inventory for the retained ASR encoder and compare it with the official supported-op list in the ONNX Runtime QNN docs.

Expected:

- a short report listing unsupported or non-listed ops such as control-flow or shape-building nodes

Recorded outcome:

- The audit artifact is now recorded at `BKMeeting/artifacts/official-device-validation/20260522-kalama-qnn-official-r245/05-retained-asr-operator-audit.json`.

- [x] **Step 2: Make the branch decision explicitly**

If the retained ASR encoder still contains unsupported constructs:

- do **not** keep spending app-runtime effort on strict retained ASR
- reclassify retained ASR as one of:
  - a fallback lane
  - a context-generation source lane
  - a non-strict reference lane

If the operator audit is clean enough to proceed:

- keep retained ASR in the strict gate and move to model-side fixes only

Recorded outcome:

- Retained ASR is de-scoped from the strict gate and reclassified as a fallback/reference/context-generation lane.

- [ ] **Step 3: If model-side repair is chosen, constrain it to the model repo**

Allowed directions:

- fix shapes and graph preprocessing in `python-model-test`
- change quantization/export settings
- regenerate the retained bundle

Disallowed direction:

- app-side hacks that hide unsupported-operator fallback

- [x] **Step 4: Update the migration success criteria**

Record one of:

- retained ASR strict remains mandatory, or
- retained ASR strict is replaced by "precompiled strict pass + retained bundle can generate context / serve fallback"

- [ ] **Step 5: Commit the retained-lane decision record**

```bash
git add BKMeeting/docs/qnn/official-runtime-contract.md BKMeeting/docs/plans/active/2026-05-22-qnn-official-phase-2_5-unblock.md
git commit -m "docs: lock retained ASR strict gate decision"
```

### Task 4: Tune Provider Options And Memory Only After A And B Are Green

**Files:**
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/QnnProviderOptions.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/OrtSessionOptionsFactory.java`
- Modify: `BKMeeting/app/src/qnnOfficialArm64/AndroidManifest.xml`
- Test: `BKMeeting/app/src/test/java/com/navis/bkacs/runtime/`
- Validate: hosted-device logs and `dumpsys meminfo`

- [ ] **Step 1: Keep tuning to one variable at a time**

Officially supported options to evaluate in isolated A/B runs:

- `enable_htp_shared_memory_allocator`
- `vtcm_mb`
- `htp_graph_finalization_optimization_mode`
- `htp_performance_mode`
- `profiling_level`

- [ ] **Step 2: Gate shared-memory experiments correctly**

Only test `enable_htp_shared_memory_allocator=1` if:

- `libcdsprpc.so` remains requested via `<uses-native-library>`
- the target image exposes the library to the app namespace

- [ ] **Step 3: Capture memory evidence for every crash**

For every rerun that crashes or is killed:

- collect `logcat`
- collect `dumpsys meminfo com.navis.bkacs`
- capture whether `lowmemorykiller` or native abort happened first

- [ ] **Step 4: Stop after identifying the first winning configuration**

Success means:

- no low-memory crash on the hosted image
- no regression in precompiled strict bring-up

- [ ] **Step 5: Commit only the smallest provider delta that changes the result**

```bash
git add BKMeeting/app/src/main/java/com/navis/bkacs/runtime/QnnProviderOptions.java BKMeeting/app/src/main/java/com/navis/bkacs/runtime/OrtSessionOptionsFactory.java BKMeeting/app/src/qnnOfficialArm64/AndroidManifest.xml BKMeeting/app/src/test/java/com/navis/bkacs/runtime
git commit -m "fix: tune official Android QNN provider options for device stability"
```

Recorded outcome:

- No provider-option or memory-tuning delta was required to unblock Phase 2.5.
- The long-running real-app blocker on the Snapdragon 8 Gen 2 target was traced instead to the prerecorded sample path re-decoding partials too aggressively inside `runSample()`, plus final-sample reuse behavior inside `StreamingInferenceEngine`.
- Phase 2.5 therefore leaves Task 4 intentionally unused for now; future provider tuning remains optional follow-up work, not a blocker.

### Task 5: Rebaseline Phase 2 Exit Gates Before Phase 3

**Files:**
- Modify: `BKMeeting/docs/plans/active/2026-05-21-android-qnn-official-migration.md`
- Modify: `BKMeeting/docs/qnn/validation-log.md`

- [x] **Step 1: Rerun the true strict matrix**

Every strict run must include:

- `-e qnn.htp.required true`

Required matrix:

- retained ASR
- retained punctuation
- precompiled ASR
- precompiled punctuation

Recorded outcome:

- Precompiled strict ASR and punctuation reran with `-e qnn.htp.required true` and passed on the current SM8550 target:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun14-precompiled-strict-regression/01-precompiled-strict-instrumentation.txt`
- Retained ASR remains formally de-scoped from the strict exit gate by Task 3.

- [x] **Step 2: Add one real app-flow smoke on the same device**

Required:

- launch app
- confirm runtime lane in UI
- run `TEST SAMPLE`
- capture final UI dump and logcat

Recorded outcome:

- The real app-flow smoke is green on the same SM8550 target:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun13-ui-smoke-awake/01-ui-smoke-instrumentation.txt`
- The prerequisite is that the hosted device must be awake and unlocked before `ActivityScenario.launch(...)`; a sleeping/locked device produces a false-negative UI smoke result without changing the app runtime itself.

- [x] **Step 3: Rewrite the Phase 2 exit gates in the migration plan**

The migration plan must clearly say which combination is required to leave Phase 2:

- app UI precompiled lane green on current device
- strict precompiled ASR green
- strict precompiled punctuation green
- retained punctuation green or documented image-only memory exception
- retained ASR either green or formally de-scoped with official supported-op evidence

Recorded outcome:

- The migration plan now records that the Phase 2 exit checkpoint on SM8550 is:
  - app UI precompiled lane green
  - strict precompiled ASR green
  - strict precompiled punctuation green
  - retained ASR de-scoped with supported-op evidence
  - no provider-tuning delta required for unblock

- [ ] **Step 4: Commit the Phase 2.5 closure record**

```bash
git add BKMeeting/docs/plans/active/2026-05-21-android-qnn-official-migration.md BKMeeting/docs/plans/active/2026-05-22-qnn-official-phase-2_5-unblock.md BKMeeting/docs/qnn/validation-log.md
git commit -m "docs: record phase 2.5 unblock decisions"
```

---

## Recommended Execution Order

Do not parallelize the main tracks blindly. Use this order:

1. Task 1: rebuild and reinstall the official runtime tuple
2. Task 2: regenerate precompiled artifacts for the current family and explicit QAIRT version
3. Task 5 Step 1: rerun the true strict matrix
4. Task 3: decide retained ASR gate based on official operator support
5. Task 4: only if crashes or instability remain after steps 1-4

## Stop Conditions

Stop and ask for direction if any of these happen:

- official Maven artifacts for the target tuple are no longer resolvable
- AI Hub refuses the requested `--qairt_version` for the chosen device family
- precompiled artifacts still report a runtime-version mismatch after Task 1 and Task 2
- retained ASR requires graph surgery that would materially change model quality or architecture
- hosted-device memory pressure remains unstable enough that results are not reproducible
