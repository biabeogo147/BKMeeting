# Android QNN Official Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Migrate BKMeeting from the legacy custom-ORT Android QNN lane to the most official Android Snapdragon NPU inference lane available today, while isolating all legacy scope on a separate branch first and deleting that legacy scope completely at the end.

**Architecture:** Treat this as a three-phase migration, not an in-place repair. Phase 1 creates a fresh migration branch and freezes the legacy QNN scope so Phase 2 cannot keep patching it. Phase 2 implements a new official Android QNN runtime lane with strict device proof on the current Snapdragon target. Phase 3 deletes every legacy custom-ORT/manual-QAIRT integration artifact, updates docs, and leaves one clean runtime story in the repo.

**Tech Stack:** Android Java, Gradle/Kotlin DSL, ONNX Runtime Android, Qualcomm Android QNN packages, Qualcomm AI Hub Workbench, QAIRT/QNN runtime, Android instrumentation tests, PowerShell helper scripts, ADB, Qualcomm Device Cloud.

---

## Why This Plan Replaces The Current Direction

The repo's current Android QNN lane is legacy in three important ways:

- It builds a custom Android ORT AAR from vendored `third_party/onnxruntime-v1.17.1`.
- It stages QAIRT `.so` files and Hexagon skels manually into the APK.
- It relies on app-owned loader/path/runtime glue instead of the newer official Android QNN distribution path.

Current official sources point to a newer and cleaner lane:

- Qualcomm-maintained `onnxruntime-qnn` positions QNN EP 2.x as a plugin EP and says custom ORT builds are no longer the preferred path.
- The Android Maven lane is explicitly documented as:
  - `com.qualcomm.qti:onnxruntime-android-qnn`
  - validated with `com.microsoft.onnxruntime:onnxruntime-android` `1.24.3`
  - and `com.qualcomm.qti:qnn-runtime` `2.45.0`
- Qualcomm AI Hub Workbench documents `precompiled_qnn_onnx` as the ONNX Runtime-compatible production artifact for Snapdragon NPU deployment.

This migration therefore has one core rule:

- **Do not spend more engineering time repairing the legacy custom-ORT Android QNN path except to freeze it safely and then delete it.**

## Canonical Decisions

Lock these before implementation:

- Phase 1 must happen before any new runtime implementation work.
- The legacy scope is frozen after Phase 1 and is not allowed to receive feature/debug fixes during Phase 2.
- Phase 2 targets the **current Snapdragon device** first. We are not using a different device as the primary strategy.
- The runtime lane should move to the official Android QNN packages before we touch model-lane promotion.
- The model lane should end at `precompiled_qnn_onnx` for production unless a hard blocker appears.
- Phase 3 must remove the legacy lane completely. No dual-maintenance tail is allowed.

## Phase 1 Execution Record

Captured on 2026-05-21:

- migration branch: `qnn-android-official-migration`
- branch-point commit: `2d72ff5410d811c2faad4d6e7c11635f476ae731`
- branch contract:
  - Phase 2 may read the legacy runtime lane, but must not keep repairing it
  - new runtime implementation work belongs only to the official lane
  - legacy files are removed together in Phase 3 once Phase 2 is proven green on the current Snapdragon device

## Legacy Scope Freeze Manifest

These paths define the legacy scope. During Phase 2 they are read-only reference material only, unless a task explicitly says "delete in Phase 3":

- `third_party/onnxruntime-v1.17.1/`
- `app/libs/onnxruntime-release.aar`
- `tools/qnn/build-ort-android-qnn.ps1`
- `tools/qnn/package-ort-android-qnn-aar.ps1`
- `tools/qnn/stage-qairt-runtime.ps1`
- `app/src/main/jniLibs/arm64-v8a/`
- `app/src/main/qnnassets/qnn/hexagon/`
- `app/src/main/java/com/navis/bkacs/runtime/QnnHtpRuntimeEnvironment.java`
- the custom-AAR detection and manual QAIRT packaging logic in `app/build.gradle.kts`
- the old runtime-device validation playbook tied to the custom AAR lane:
  - `docs/qnn/playbook.md`
  - `docs/qnn/validation-log.md`
  - `docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md`

## Target End State

At the end of this plan:

- Android NPU inference uses the official Android QNN runtime lane, not a custom ORT AAR.
- BKMeeting has one supported Snapdragon/NPU path.
- Strict instrumentation on the current Snapdragon device proves real NPU ownership.
- The retained QDQ ONNX lane works first.
- The production lane moves to AI Hub `precompiled_qnn_onnx`.
- Legacy custom-ORT/manual-QAIRT scope is deleted completely.

## Validation Ladder

The Phase 2 migration must follow this order:

1. Prove the official Android runtime package can be resolved and built locally.
2. Prove the Java API surface needed for Android session creation is available.
3. Prove strict HTP on the retained QDQ lane on the current Snapdragon device.
4. Prove strict HTP on the precompiled AI Hub lane on the current Snapdragon device.
5. Delete the legacy lane only after the new lane is green.

## Phase 2.5 Escalation Rule

If Phase 2 hits any of these blockers:

- runtime-version mismatch between app and precompiled context
- retained strict failing because the graph cannot stay fully on QNN
- hosted-device memory instability obscuring device-proof results

stop normal Phase 2 execution and switch to:

- `docs/plans/active/2026-05-22-qnn-official-phase-2_5-unblock.md`

Phase 3 remains blocked until that Phase 2.5 sub-plan is complete.

## Phase 2 Exit Checkpoint

Checkpoint date: 2026-05-22

Phase 2 is considered green on the current Snapdragon 8 Gen 2 target when all of the following are true:

- the real app UI precompiled lane is green on the same device
- strict precompiled ASR is green with `-e qnn.htp.required true`
- strict precompiled punctuation is green with `-e qnn.htp.required true`
- retained ASR remains formally de-scoped from the strict exit gate by supported-op evidence
- no additional provider-tuning delta is required for the unblock

Recorded evidence on `Kalama for arm64` / SM8550:

- real app-flow smoke:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun13-ui-smoke-awake/01-ui-smoke-instrumentation.txt`
- strict precompiled regression rerun:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun14-precompiled-strict-regression/01-precompiled-strict-instrumentation.txt`
- prerecorded sample-mode regression proof:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun11-no-postprocess-sample-mode/01-no-postprocess-instrumentation.txt`

Interpretation:

- The Phase 2.5 sub-plan is now functionally complete.
- Phase 3 cleanup is unlocked by technical evidence, but should still wait for an explicit decision to start deletion work.

---

## Phase 1: New Branch And Legacy Freeze

### Task 1: Create The Migration Branch

**Files:**
- Modify: none
- Document: `docs/plans/active/2026-05-21-android-qnn-official-migration.md`

- [ ] **Step 1: Confirm the current workspace state and capture the branch point**

Run:

```powershell
git -c safe.directory=D:/DS-AI/BKMeeting-Research/BKMeeting status --short
git -c safe.directory=D:/DS-AI/BKMeeting-Research/BKMeeting rev-parse HEAD
```

Expected:

- dirty-tree state is understood and recorded
- branch-point commit SHA is captured in the migration notes

- [ ] **Step 2: Create the migration branch**

Run:

```powershell
git -c safe.directory=D:/DS-AI/BKMeeting-Research/BKMeeting switch -c qnn-android-official-migration
```

Expected:

- the repo is now on a dedicated migration branch

- [ ] **Step 3: Record the branch contract**

Write into migration notes and PR description later:

- Phase 2 cannot patch the legacy runtime lane.
- Any debugging energy goes into the new lane only.
- Legacy files are deleted together in Phase 3.

- [ ] **Step 4: Commit the plan document**

```bash
git add docs/plans/active/2026-05-21-android-qnn-official-migration.md
git commit -m "docs: add official Android QNN migration plan"
```

### Task 2: Freeze The Legacy Scope Explicitly

**Files:**
- Create: `docs/qnn/legacy-scope-freeze.md`
- Modify: `docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md`

- [ ] **Step 1: Write the freeze manifest**

Create `docs/qnn/legacy-scope-freeze.md` with:

- the exact legacy paths listed above
- a rule that Phase 2 may read but not modify them
- the Phase 3 deletion promise

- [ ] **Step 2: Mark the old active plan as frozen**

Add a banner at the top of `docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md` saying:

- it is now legacy reference only
- it must not receive new implementation work
- the replacement plan is `2026-05-21-android-qnn-official-migration.md`

- [ ] **Step 3: Commit the freeze markers**

```bash
git add docs/qnn/legacy-scope-freeze.md docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md
git commit -m "docs: freeze legacy custom ORT QNN scope"
```

---

## Phase 2: Official Android QNN Migration

### Task 3: Lock The Official Runtime Contract Before Coding

**Files:**
- Create: `docs/qnn/official-runtime-contract.md`
- Reference: official ONNX Runtime and Qualcomm docs

- [ ] **Step 1: Inventory the official runtime contract**

Record:

- Android package coordinates
- version matrix
- supported Java registration API
- required provider options
- any packaging or proguard requirements

- [ ] **Step 2: Decide the exact first target contract**

Initial target should be:

- `com.microsoft.onnxruntime:onnxruntime-android:1.24.3`
- `com.qualcomm.qti:onnxruntime-android-qnn`
- `com.qualcomm.qti:qnn-runtime:2.45.0`

If those exact versions are unavailable in the current environment, record the nearest official supported tuple before touching code.

- [ ] **Step 3: Define the first acceptable Java API**

One of these must be chosen and documented from real artifact inspection:

1. `SessionOptions.addQnn(Map<String, String>)`
2. Plugin-EP registration path
3. another official Android API surface exposed by the package

- [ ] **Step 4: Commit the runtime contract**

```bash
git add docs/qnn/official-runtime-contract.md
git commit -m "docs: lock official Android QNN runtime contract"
```

### Task 4: Add A New Official Runtime Surface Without Touching Legacy Logic

**Files:**
- Modify: `app/build.gradle.kts`
- Modify: runtime-selection files under `app/src/main/java/com/navis/bkacs/runtime/`
- Test: `app/src/test/java/com/navis/bkacs/runtime/`

- [ ] **Step 1: Write the failing build/runtime tests**

Add tests that assert:

- the new flavor/surface does not depend on the legacy custom AAR
- the new surface does not require manual QAIRT staging helpers
- the provider options match the chosen official contract

- [ ] **Step 2: Run tests to verify they fail**

Run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Expected:

- new tests fail because the official lane is not implemented yet

- [ ] **Step 3: Implement the new runtime surface**

Add a new runtime lane, for example:

- `qnnOfficialArm64`

Implementation rules:

- do not modify frozen legacy build paths
- add a parallel official lane instead
- use only official package dependencies for the new lane
- remove app-owned path/preload/env glue from the new lane

- [ ] **Step 4: Run unit tests**

Run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Expected:

- unit tests pass

- [ ] **Step 5: Commit**

```bash
git add app/build.gradle.kts app/src/main/java/com/navis/bkacs/runtime app/src/test/java/com/navis/bkacs/runtime
git commit -m "feat: add official Android QNN runtime surface"
```

### Task 5: Build A Minimal Official-Lane Smoke App

**Files:**
- Modify: Android instrumentation test sources under `app/src/androidTest/java/com/navis/bkacs/runtime/`
- Modify: any test-support wiring needed for the new runtime lane

- [ ] **Step 1: Write the failing instrumentation smoke tests**

Add Android tests for the new lane that prove:

- runtime lane selection is the official one
- ORT/QNN session creation can be attempted without legacy runtime glue
- strict CPU fallback disable still behaves honestly

- [ ] **Step 2: Build the new flavor and test APKs**

Run:

```powershell
.\gradlew.bat :app:assembleQnnOfficialArm64Debug :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Expected:

- build succeeds

- [ ] **Step 3: Commit**

```bash
git add app/src/androidTest/java/com/navis/bkacs/runtime
git commit -m "test: add official Android QNN lane smoke coverage"
```

### Task 6: Prove Strict HTP On The Current Snapdragon Device With Retained QDQ Models

**Files:**
- Modify if needed: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/`
- Modify if needed: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/`
- Output: `artifacts/qnn-device-validation/...`

- [ ] **Step 1: Install the new official-lane APKs on the current Snapdragon target**

Use direct `adb install` against the current tunnel/device.

- [ ] **Step 2: Run strict ASR retained-lane test**

Run the Android instrumentation test for:

- retained `zipformer/qnn_u16u8`

- [ ] **Step 3: Run strict punctuation retained-lane test**

Run the Android instrumentation test for:

- retained `vpcd/qnn_fixed_1024x128`

- [ ] **Step 4: Capture logs and summarize device proof**

Record:

- session options
- provider used
- whether real HTP ownership is achieved
- any residual warnings

- [ ] **Step 5: Stop if retained strict is red**

If retained QDQ lane is still failing:

- do not move to precompiled lane
- fix only the official runtime lane

- [ ] **Step 6: Commit evidence updates**

```bash
git add docs/qnn/validation-log.md artifacts/qnn-device-validation
git commit -m "test: record official Android QNN retained-lane validation"
```

### Task 7: Promote The Model Lane To AI Hub `precompiled_qnn_onnx`

**Files:**
- Modify: model-bundle selection/runtime wiring as needed
- Test: ASR and punctuation strict tests for precompiled lanes
- Document: `docs/qnn/playbook.md` or its replacement

- [ ] **Step 1: Write failing tests for precompiled lane on the new runtime**

Cover:

- `models/asr/zipformer/precompiled_qnn_onnx`
- `models/punctuation/vpcd/precompiled_qnn_onnx`

- [ ] **Step 2: Run the tests and verify they fail before implementation**

- [ ] **Step 3: Implement the minimal production-lane wiring**

Rules:

- keep runtime lane official
- only adjust model-lane wiring now
- do not reintroduce manual QAIRT glue

- [ ] **Step 4: Run strict tests on device**

Expected:

- strict precompiled ASR passes
- strict precompiled punctuation passes

- [ ] **Step 5: Commit**

```bash
git add app/src/main app/src/androidTest docs/qnn
git commit -m "feat: enable AI Hub precompiled QNN lane on official Android runtime"
```

---

## Phase 3: Delete Legacy Scope Completely

### Task 8: Delete Legacy Custom-ORT Runtime Build And Packaging

**Files:**
- Delete: `third_party/onnxruntime-v1.17.1/`
- Delete: `app/libs/onnxruntime-release.aar`
- Delete: `tools/qnn/build-ort-android-qnn.ps1`
- Delete: `tools/qnn/package-ort-android-qnn-aar.ps1`
- Delete: `tools/qnn/stage-qairt-runtime.ps1`
- Delete: `app/src/main/jniLibs/arm64-v8a/`
- Delete: `app/src/main/qnnassets/qnn/hexagon/`

- [ ] **Step 1: Remove the legacy files and directories**

- [ ] **Step 2: Remove build references**

Clean `app/build.gradle.kts` so it no longer:

- scans `app/libs/onnxruntime*.aar`
- inspects custom AAR contents
- treats manual QAIRT staging as the runtime source of truth

- [ ] **Step 3: Run build verification**

Run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleQnnOfficialArm64Debug --no-daemon
```

Expected:

- builds succeed with no legacy artifacts present

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "refactor: remove legacy custom ORT Android QNN integration"
```

### Task 9: Delete Legacy Runtime Glue And Old Plans

**Files:**
- Delete: `app/src/main/java/com/navis/bkacs/runtime/QnnHtpRuntimeEnvironment.java`
- Delete or archive: legacy-only docs under `docs/qnn/` and the old active plan if fully superseded
- Modify: `docs/qnn/playbook.md` or replace it with the new official-lane runbook

- [ ] **Step 1: Remove legacy runtime glue from app code**

Delete or remove references to:

- custom loader glue
- manual env/path workarounds
- app-owned QNN native staging assumptions

- [ ] **Step 2: Replace documentation**

The docs set must end with:

- one official runtime runbook
- one current validation log
- one current active migration or validation plan

The old custom-ORT/device-validation plan must no longer be the active source of truth.

- [ ] **Step 3: Run repo-wide search to prove cleanup**

Run:

```powershell
rg -n "onnxruntime-v1.17.1|onnxruntime-release.aar|stage-qairt-runtime|QnnHtpRuntimeEnvironment|app/libs/onnxruntime|src/main/jniLibs/arm64-v8a|src/main/qnnassets/qnn/hexagon" .
```

Expected:

- no implementation references remain
- any remaining hits are historical archive docs only, or zero hits if archives are also cleaned

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "docs: finalize official Android QNN migration and remove legacy references"
```

### Task 10: Final Device Proof And Handoff

**Files:**
- Output: `artifacts/qnn-device-validation/...`
- Modify: final runbook and summary docs

- [ ] **Step 1: Rebuild and reinstall the final official lane**

- [ ] **Step 2: Rerun strict retained and precompiled tests on the current Snapdragon device**

- [ ] **Step 3: Record the final production recommendation**

The final recommendation must answer:

- which runtime lane ships
- which model lane ships
- what versions are pinned
- what evidence proves real NPU execution

- [ ] **Step 4: Commit final handoff**

```bash
git add docs/qnn artifacts/qnn-device-validation
git commit -m "docs: hand off official Android QNN production lane"
```

## 2026-05-22 Completion Checkpoint

This plan is now functionally complete on branch `qnn-android-official-migration`.

Closed outcomes:

- Phase 2.5 was proven green on `Kalama for arm64` / SM8550 with:
  - strict precompiled ASR pass
  - strict precompiled punctuation pass
  - real app smoke pass through `QnnOfficialPrecompiledLaneSmokeTest`
- Phase 3 removed the live legacy custom-ORT/manual-QAIRT repo scope:
  - vendored ORT source snapshot
  - repo-staged ORT AAR
  - repo-staged QNN JNI runtime directory
  - repo-staged Hexagon skel asset directory
  - legacy build/package/stage helper scripts
  - legacy runtime glue class
- Post-cleanup verification stayed green:
  - `:app:testCpuCompatDebugUnitTest`
  - `:app:testQnnOfficialArm64DebugUnitTest`
  - `:app:assembleCpuCompatDebug`
  - `:app:assembleQnnOfficialArm64Debug`
  - `:app:assembleQnnOfficialArm64DebugAndroidTest`
  - device strict precompiled reruns
  - device UI smoke rerun

Remaining note:

- direct native QAIRT probe is retained only as a diagnostic tool and can drift independently of the shipping app lane; the canonical production proof for this plan is the official app lane on-device instrumentation.

---

## Success Criteria

This plan is complete only when all of these are true:

- the migration happened on a new branch
- the legacy scope was frozen before Phase 2
- strict HTP works on the current Snapdragon device with the new official runtime lane
- AI Hub `precompiled_qnn_onnx` is the production model lane
- the legacy custom-ORT Android QNN scope is fully deleted
- no dual-maintenance path remains in the repo

## Failure Gates

Stop and reassess if any of these happen:

- the official Android QNN packages do not expose a usable Java API for BKMeeting's app architecture
- the official Android lane still reproduces the same `14001` failure on the current device
- the official runtime lane requires private runtime glue comparable to the legacy lane
- AI Hub `precompiled_qnn_onnx` cannot satisfy BKMeeting's model contract without unacceptable runtime complexity

If a failure gate is hit, open a fresh decision memo before coding further.
