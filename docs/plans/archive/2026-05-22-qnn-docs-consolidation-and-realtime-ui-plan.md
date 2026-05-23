# QNN Docs Consolidation And Realtime Sample UI Recovery Plan

Status: completed on 2026-05-23. The live QNN docs were consolidated and the realtime sample UI contract was re-proved on emulator.

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Clean up `docs/qnn` so it reflects one coherent official Android QNN story, and restore incremental realtime text updates in the app UI during `TEST SAMPLE` on the emulator without reintroducing the old sample-flow slowdown.

**Architecture:** Treat this as two linked tracks with a single shared contract. Track A reduces documentation sprawl by merging overlapping migration/runtime-history documents into one canonical QNN migration document and deleting stale troubleshooting/freezer docs from live scope. Track B fixes the app-owned partial-result contract in the shared ASR pipeline so sample playback can show incremental text again on emulator-safe CPU validation while preserving the official `qnnOfficialArm64` lane semantics.

**Tech Stack:** Android Java, Gradle/Kotlin DSL, Android instrumentation, Robolectric, ADB/emulator, ONNX Runtime Android, Qualcomm QNN Android Maven lane, Qualcomm AI Hub precompiled artifacts, Markdown docs.

---

## Why This Plan Exists

Two separate cleanup/fix needs have converged:

1. `docs/qnn` currently contains overlapping narrative, contract, and execution-history files, and several live docs still point to stale blocker documents that are no longer part of the maintained path.
2. The app now completes `TEST SAMPLE`, but the user no longer sees incremental text in `tv_realtime`; only the final punctuated text appears at the end.

These are linked operationally:

- the docs should explain the current official lane, not the superseded bring-up detours
- the app should expose the current user-facing behavior contract clearly enough that emulator validation can guard it

---

## Current Findings

### Docs overlap

The live `docs/qnn` folder currently contains these overlapping files:

- `docs/qnn/cpu-to-qnn-migration.md`
- `docs/qnn/official-runtime-contract.md`
- `docs/qnn/qnn-migration-execution-report.md`

These files all describe adjacent parts of the same story:

- why the repo moved from CPU-only to QNN
- what the final official runtime contract is
- what was actually done during the migration

Stale live-scope files also remain:

- `docs/qnn/legacy-scope-freeze.md`
- `docs/qnn/htp-device-create-failure.md`

Cross-references to those files still exist in:

- `docs/README.md`
- `docs/qnn/playbook.md`
- `docs/qnn/validation-log.md`
- `docs/qnn/qualcomm-official-pipeline-options.md`

Historical plan/archive references may remain, but live canonical docs should stop depending on them.

### Realtime UI bug is in shared app logic

The current app already has a valid UI path for partial text:

- partial events are reduced into `AsrUiState.realtimeText` in `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- `tv_realtime` is rendered from that field in `app/src/main/java/com/navis/bkacs/MainActivity.java`

The user-visible gap comes earlier in the pipeline:

- `runSample()` currently calls `runExternalFrames(frames, false)` in `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- that means sample playback now suppresses partial emission entirely
- this was likely introduced to avoid the earlier offline sample regression where repeated partial decodes stretched sample completion dramatically

There is also a second, separate constraint:

- punctuation partial processing is guarded by `modelConfig.isRealtime` in `StreamingAsrOrchestrator.shouldPostProcessPartial()`
- all current punctuation catalog entries still use the constructor path where `isRealtime=false`
- therefore punctuated partials are not the current default contract

This gives us a clean design boundary:

- partial UI should be restored first as raw incremental ASR text
- final UI can remain the punctuated/cased result
- realtime punctuation, if desired later, should be an explicit opt-in and must not block raw partial text

### Emulator-only validation is useful, but bounded

Fixing the partial-result contract on emulator is valuable because the affected code is shared across CPU and QNN lanes:

- `StreamingAsrOrchestrator`
- `AsrViewModel`
- `MainActivity`
- post-process selection logic

So if we fix the bug in those shared layers, the behavior should carry to NPU devices too.

However, emulator validation does **not** prove:

- QNN session creation
- NPU latency/performance
- target-specific transport or vendor-library issues

Plan implication:

- emulator is sufficient to fix and guard the realtime UI contract
- emulator is not sufficient to make new claims about QNN strictness

---

## Official Constraints To Preserve

These constraints come from the maintained official documentation and must remain true after cleanup:

- Qualcomm-maintained `onnxruntime-qnn` documents the Android Maven package `com.qualcomm.qti:onnxruntime-android-qnn`, validated with:
  - `com.microsoft.onnxruntime:onnxruntime-android:1.24.3`
  - `com.qualcomm.qti:qnn-runtime:2.45.0`
- ONNX Runtime QNN docs document `backend_type=htp` / `backend_path` configuration and `ep.context_enable` for generating QNN context binaries.
- Qualcomm AI Hub documents `precompiled_qnn_onnx` as an ONNX Runtime-compatible model that embeds a precompiled QNN binary, and states that context binaries are device-specific.
- Android documents that vendor-provided non-NDK shared libraries on API 31+ require `<uses-native-library>` to be made accessible.

Primary sources:

- ONNX Runtime QNN EP docs:
  - <https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html>
- Qualcomm-maintained Android QNN Maven docs:
  - <https://github.com/onnxruntime/onnxruntime-qnn/blob/main/docs/execution_providers/QNN-ExecutionProvider.md>
- Qualcomm AI Hub compile docs:
  - <https://workbench.aihub.qualcomm.com/docs/hub/compile_examples.html>
- Android `<uses-native-library>` docs:
  - <https://developer.android.com/guide/topics/manifest/uses-native-library-element>

---

## Success Criteria

This plan is complete only when all of these are true:

- `docs/qnn` has one canonical migration/runtime-history document instead of three overlapping ones.
- `legacy-scope-freeze.md` and `htp-device-create-failure.md` are removed from live doc scope.
- All live doc references point to the new canonical document or to still-maintained docs.
- `TEST SAMPLE` on the emulator shows non-empty incremental text in `tv_realtime` before the final result appears.
- The final result still completes successfully and remains punctuated/cased where expected.
- The fix does not regress the earlier sample-flow completion problem.
- Emulator verification proves the shared UI contract on `cpuCompat`.
- The implementation leaves `qnnOfficialArm64` untouched semantically except where the shared pipeline fix naturally applies.

---

## Track A: Consolidate `docs/qnn`

### Task 1: Define the canonical doc map

**Decision:** replace the three overlapping docs with one stable canonical file:

- Create: `docs/qnn/android-qnn-official-migration.md`

Keep these as the long-lived QNN doc set:

- `docs/qnn/android-qnn-official-migration.md`
- `docs/qnn/qualcomm-official-pipeline-options.md`
- `docs/qnn/playbook.md`
- `docs/qnn/validation-log.md`

Archive or delete from live scope:

- delete `docs/qnn/cpu-to-qnn-migration.md`
- delete `docs/qnn/official-runtime-contract.md`
- delete `docs/qnn/qnn-migration-execution-report.md`
- delete `docs/qnn/legacy-scope-freeze.md`
- delete `docs/qnn/htp-device-create-failure.md`

- [ ] **Step 1: Create the new canonical merge target**

Structure it with these sections:

1. Current official Android QNN lane
2. Runtime/version contract
3. Migration chronology and major decisions
4. Key execution milestones and fixes
5. Final repo state and what was deleted
6. Where to look next:
   - `playbook.md`
   - `validation-log.md`
   - `qualcomm-official-pipeline-options.md`

- [ ] **Step 2: Move content into the new canonical doc**

Source mapping:

- from `cpu-to-qnn-migration.md`
  - keep the migration rationale and version anchors that are still historically useful
- from `official-runtime-contract.md`
  - keep only the final official lane contract and remove obsolete provisional pins
- from `qnn-migration-execution-report.md`
  - keep the major execution steps and outcomes
  - compress redundant rerun detail that belongs in artifacts/logs, not canonical docs

- [ ] **Step 3: Delete stale live docs**

Delete once the merged doc is in place:

- `docs/qnn/cpu-to-qnn-migration.md`
- `docs/qnn/official-runtime-contract.md`
- `docs/qnn/qnn-migration-execution-report.md`
- `docs/qnn/legacy-scope-freeze.md`
- `docs/qnn/htp-device-create-failure.md`

### Task 2: Scrub live cross-references

**Files:**

- Modify: `docs/README.md`
- Modify: `docs/qnn/playbook.md`
- Modify: `docs/qnn/validation-log.md`
- Modify: `docs/qnn/qualcomm-official-pipeline-options.md`

- [ ] **Step 1: Update the top-level docs map**

Replace old references in `docs/README.md` so new readers see only the cleaned QNN map.

- [ ] **Step 2: Update QNN doc entrypoints**

In `docs/qnn/playbook.md` and `docs/qnn/validation-log.md`:

- replace references to deleted docs
- point migration/history readers to `android-qnn-official-migration.md`
- keep `playbook.md` focused on current operational steps
- keep `validation-log.md` focused on dated checkpoints

- [ ] **Step 3: Decide how to handle completed active plans**

If the migration plans are already complete:

- move completed plans from `docs/plans/active/` to `docs/plans/archive/`, or
- add an explicit completion note and remove them from the “live dependency” path

This prevents active-plan files from masquerading as current canonical runtime docs.

### Task 3: Verify docs cleanup is complete

- [ ] **Step 1: Search for stale references**

Run:

```powershell
rg -n "cpu-to-qnn-migration|official-runtime-contract|qnn-migration-execution-report|legacy-scope-freeze|htp-device-create-failure" BKMeeting/docs
```

Expected:

- only archived historical references may remain
- no live canonical doc should require the deleted files

- [ ] **Step 2: Sanity-check formatting**

Run:

```powershell
git diff --check
```

Expected:

- no Markdown formatting issues introduced during consolidation

---

## Track B: Restore Realtime Sample UI On Emulator

### Desired user-visible contract

For `TEST SAMPLE`:

- `tv_realtime` should start showing incremental text before the segment completes
- `tv_final` should continue to show the final completed result
- the final result may remain post-processed/punctuated
- the realtime path must not reintroduce the old multi-minute sample slowdown

For live microphone mode:

- existing partial behavior must not regress

### Task 4: Lock the failing behavior in tests first

**Files:**

- Modify: `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/SampleFlowInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Optional add: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatRealtimeSampleSmokeTest.java`

- [ ] **Step 1: Add a ViewModel-level partial-before-final regression test**

Prove the UI state contract explicitly:

- partial event sets `realtimeText`
- final event clears `realtimeText` and preserves `finalText`
- stop after final does not erase `finalText`

- [ ] **Step 2: Add an engine/instrumentation proof that `runSample()` emits at least one partial**

Extend `SampleFlowInstrumentationTest` or add a sibling test that records:

- initialization
- count of `RecognitionEvent.PartialResult`
- final result

Expected:

- at least one non-empty partial event before the final result

- [ ] **Step 3: Add a UI smoke assertion on emulator**

Extend `CpuCompatLaneSmokeTest` or add a new smoke test that waits for:

- `tv_realtime` becoming non-empty during sample playback
- then `tv_final` becoming non-empty at completion

This test should assert order, not just end state.

### Task 5: Refactor partial-emission policy

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Inspect/possibly modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Inspect/possibly modify: `app/src/main/baseassets/asr_config.json`

- [ ] **Step 1: Replace the boolean sample/live partial switch with an explicit policy**

Current problem:

- `runExternalFrames(..., false)` disables all partials for sample mode

Refactor to an explicit policy, for example:

- `LIVE_REALTIME`
- `SAMPLE_THROTTLED`
- `FINAL_ONLY`

This avoids future “one boolean, three behaviors” drift.

- [ ] **Step 2: Restore sample partials with bounded cost**

Implement a sample-specific policy that is safe on emulator:

- emit partials at a coarser interval than live mode
- optionally emit only when decoded text changes
- preserve the final-result fast path and cached-final reuse

Target effect:

- visible incremental updates
- no return to the earlier decode-storm behavior

- [ ] **Step 3: Keep raw partials independent from punctuation**

Do **not** make partial visibility depend on realtime punctuation support.

Preferred contract:

- partial UI shows raw ASR text/tokens
- final UI shows post-processed text

If punctuated partials are desirable later, add them as an optional enhancement rather than a precondition for showing any partial text.

### Task 6: Decide the punctuation partial policy explicitly

**Files:**

- Inspect: `app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java`
- Inspect: `app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- Inspect: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`

- [ ] **Step 1: Document the default contract**

State clearly in code comments/tests/docs:

- `isRealtime=false` means no realtime punctuation pass
- that must not suppress raw partial text

- [ ] **Step 2: Decide whether to leave punctuation partials disabled**

Default recommendation for this cleanup:

- leave punctuation realtime disabled
- ship raw partials + punctuated final

Reason:

- simpler UX contract
- cheaper on emulator and device
- avoids tying partial responsiveness to punctuation-model throughput

### Task 7: Verify on emulator only

**Build/test commands:**

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
```

**Manual/emulator-side checks:**

```powershell
adb shell am start -n com.navis.bkacs/.MainActivity
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml artifacts/android-ui/
```

- [ ] **Step 1: Reprove unit and instrumentation tests**

Expected:

- new partial/UI tests pass on `cpuCompat`
- existing final-result smoke still passes

- [ ] **Step 2: Capture emulator evidence**

Capture at least:

- one UI snapshot during partial rendering
- one UI snapshot after final result

- [ ] **Step 3: Check for regressions**

Watch for:

- empty final result
- `Model not ready`
- `Decode error`
- sample flow timing regressing dramatically compared with the current green baseline

---

## What Emulator Validation Does And Does Not Solve For NPU

### What it likely solves automatically

If the implementation only changes shared app logic, then a successful emulator fix should carry to Snapdragon devices for the same user-visible behavior:

- partial-event generation policy
- ViewModel state reduction
- activity rendering of partial/final text
- raw-partial vs punctuated-final contract

### What it does not solve automatically

Emulator success does not re-prove:

- HTP session creation
- QNN strict operator placement
- target-device performance or memory pressure
- vendor-library packaging issues

### Practical interpretation

This plan is still worth doing on emulator first because the current bug is app-owned and shared.

After implementation, the repo should treat the result as:

- **UI contract fixed for all lanes by design**
- **NPU runtime still only previously proven by the last green hosted-device run**

Do not claim a new NPU validation checkpoint unless a real Snapdragon rerun happens later.

---

## Final Exit Checklist

- [ ] `docs/qnn/android-qnn-official-migration.md` created and populated
- [ ] overlapping/stale QNN docs removed from live scope
- [ ] docs entrypoints updated
- [ ] realtime sample partial contract locked in tests
- [ ] sample mode emits visible partial text again on emulator
- [ ] final result remains green
- [ ] no regression to the old slow sample behavior
- [ ] emulator evidence captured
- [ ] no new claims made about NPU strictness beyond previously proven checkpoints
