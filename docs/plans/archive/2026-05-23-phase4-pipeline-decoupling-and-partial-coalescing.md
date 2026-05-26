# Phase 4 Pipeline Decoupling And Partial Coalescing Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent partial decode work from blocking frame ingest and sample-frame draining, while preserving ordering guarantees and making backlog/coalescing measurable.

**Architecture:** Phase 3 already made each partial cheaper, but `StreamingAsrOrchestrator` still executes ingest, VAD, feature acceptance, and partial decode on the same worker. Phase 4 introduces a dedicated decode worker with latest-only coalescing, plus snapshot-based partial/final decode in `StreamingInferenceEngine` so ingest can continue appending audio/features without waiting for ONNX decode to finish.

**Tech Stack:** Android Java, ONNX Runtime Android, JUnit4, Android instrumentation, ADB, PowerShell benchmark helpers, emulator-based QA.

---

## Why Phase 4 Exists

Phase 3 result:

- `TTFP_MS_MEDIAN = 78`
- `FINAL_MS_MEDIAN = 33541`
- `DECODER_SESSION_RUNS_MEDIAN = 1727`
- `PARTIAL_TOTAL_MS_P95` is still high enough that a slow partial can monopolize the pipeline worker

Interpretation:

- each partial is cheaper than before
- the app still risks stale UI if partial work and frame ingest share one worker
- sample mode can still drain frames faster than decode can keep up, so a queue/coalescing strategy is now worth more than another decoder micro-optimization

That means Phase 4 should pull in these improvements:

- dedicated partial/final decode executor
- latest-only coalescing for stale partial requests
- snapshot-safe decode so ingest can continue while decode runs
- decode backlog / coalescing metrics in benchmark output

These items stay out of scope for Phase 4:

- DSP/allocation refactor
- punctuation redesign
- model export / quantization changes
- QNN runtime tuning

## Scope Lock

Phase 4 must not:

- change model assets
- change beam policy defaults from Phase 3
- remove Phase 2 resume behavior
- move punctuation out of its current final/partial contract

Phase 4 is complete only when:

- `enablePhase4` can disable the new orchestration path
- stale partial requests are coalesced rather than queued unboundedly
- perf snapshots expose backlog/coalescing counters
- partial-before-final ordering still holds

## Starting Point

Reference artifacts:

- Phase 3 report: `docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md`
- Phase 3 benchmark: `artifacts/perf/20260523-phase3-first-partial-policy-193548/summary.json`

Expected active toggles before starting:

```json
"inference": {
  "enablePhase1": false,
  "enablePhase2": true,
  "enablePhase3": true
}
```

## Files And Responsibilities

### Runtime / orchestration

- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`

### Tests

- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

### Benchmark / reporting

- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create after completion: `docs/improvement-process/phase4-<date>-pipeline-decoupling-and-partial-coalescing.md`

---

## Task 0: Freeze The Phase 3 Baseline

- [ ] **Step 1: Confirm config toggles**

Verify `app/src/main/baseassets/asr_config.json` still has:

```json
"enablePhase1": false,
"enablePhase2": true,
"enablePhase3": true
```

- [ ] **Step 2: Rehydrate the Phase 3 summary if needed**

Run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1 -RunRoot .\artifacts\perf\20260523-phase3-first-partial-policy-193548
```

Expected:

- `summary.json` and `summary.md` remain present and readable

---

## Task 1: Add The Phase 4 Toggle And Backlog Metrics

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`

- [ ] **Step 1: Write the failing tests**

Add coverage for:

- `enablePhase4`
- `partialDecodeBacklogMax`
- `partialDecodeCoalescedCount`

- [ ] **Step 2: Run the targeted tests to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.AsrConfigLoaderTest" --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

Expected:

- failure because the Phase 4 fields do not exist yet

- [ ] **Step 3: Add the new config field and perf counters**

Defaults:

- `enablePhase4 = true`

Perf counters:

- `partialDecodeBacklogMax`
- `partialDecodeCoalescedCount`

- [ ] **Step 4: Re-run the targeted tests to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.AsrConfigLoaderTest" --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

---

## Task 2: Make Partial/Final Decode Snapshot-Safe

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`

- [ ] **Step 1: Write the failing contract tests**

Add tests for small helpers that define snapshot-safe behavior:

- new-segment snapshots must not reuse prior-segment partial progress
- Phase 4 dispatch mode must prefer async/coalesced decode only when enabled

- [ ] **Step 2: Run the targeted tests to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --no-daemon
```

Expected:

- failure because Phase 4 snapshot/dispatch helpers do not exist yet

- [ ] **Step 3: Refactor `StreamingInferenceEngine` to decode from snapshots**

Rules:

- `acceptAudioChunk()` may keep appending while decode is running
- partial decode captures only the current feature/timestamp snapshot, then runs encoder/decoder off the live buffer lock
- finalization captures the segment snapshot, resets live buffers for the next segment, then finishes decode on the captured snapshot
- Phase 2 resume and Phase 3 policy still apply to the snapshot being decoded

- [ ] **Step 4: Re-run the targeted tests to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --no-daemon
```

---

## Task 3: Split Ingest From Decode And Coalesce Stale Partials

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

- [ ] **Step 1: Keep the current synchronous path behind `enablePhase4=false`**

Do not delete the old behavior until the async path is green.

- [ ] **Step 2: Add a dedicated decode executor**

Structure:

- ingest worker owns queue polling, preprocess, VAD, and `acceptAudioChunk()`
- decode worker owns `decodePartial()` and `finalizeSegment()`
- at most one in-flight partial decode plus one latest pending partial request

- [ ] **Step 3: Coalesce stale partial requests**

Rules:

- if no decode is in flight, submit immediately
- if one decode is in flight, replace any older pending partial with the newest request
- record a coalescing event when an older pending request is overwritten

- [ ] **Step 4: Preserve ordering guarantees**

Rules:

- final result must still arrive after any earlier partials for the same segment
- after finalization, new segment partials must not reuse previous-segment decode state
- sample/live partial emission semantics remain distinct

- [ ] **Step 5: Re-run instrumentation to verify behavior**

Run:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Expected:

- both tests green
- partial still appears before final
- backlog/coalescing counters are published

---

## Task 4: Surface Backlog Metrics In Benchmark Output

**Files:**

- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`

- [ ] **Step 1: Add benchmark summary support**

Expose:

- `partialDecodeBacklogMax`
- `partialDecodeCoalescedCount`

- [ ] **Step 2: Tighten instrumentation assertions**

Add assertions that:

- `partialDecodeBacklogMax >= 0`
- `partialDecodeCoalescedCount >= 0`
- `droppedFrameCount = 0` for the reproducible sample harness

- [ ] **Step 3: Re-run the focused instrumentation**

Run:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

---

## Task 5: Benchmark, QA, And Report Phase 4

**Files:**

- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create after completion: `docs/improvement-process/phase4-<date>-pipeline-decoupling-and-partial-coalescing.md`

- [ ] **Step 1: Run the full local verification**

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
```

- [ ] **Step 2: Install and run instrumentation**

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

- [ ] **Step 3: Run the benchmark harness**

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase4-pipeline-decoupling
```

- [ ] **Step 4: Run user-style emulator QA**

Use adb-driven launch, tap, UI dump, screenshot, and logcat capture on `TEST SAMPLE`.

- [ ] **Step 5: Write the improvement report**

Include:

- exact commands run
- async/coalescing design
- new counters and what they mean
- median deltas vs Phase 3
- whether `enablePhase4=true` stayed active for the benchmark

## Phase 4 Success Gate

Compared with `artifacts/perf/20260523-phase3-first-partial-policy-193548/summary.json`:

- `PARTIAL_TOTAL_MS_P95_MEDIAN` drops by at least `15%`
- `FINAL_MS_MEDIAN` does not regress by more than `5%`
- `DROPPED_FRAME_COUNT_MEDIAN` stays `0`
- `PARTIAL_DECODE_BACKLOG_MAX_MEDIAN <= 1`
- `PARTIAL_DECODE_COALESCED_COUNT_MEDIAN > 0`
- partial-before-final UI tests stay green

## Expected Outcome

After this phase, the remaining performance problem should be clearly narrowed to either:

- Java-side feature extraction / buffering churn
- final punctuation cost
- model/runtime-level limits that only Phase 5+ can attack

At that point the app should no longer waste responsiveness because partial decode monopolizes the same worker that must keep ingesting audio and feeding UI updates.
