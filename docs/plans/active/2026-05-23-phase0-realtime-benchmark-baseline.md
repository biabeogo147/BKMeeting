# Phase 0 Realtime Benchmark Baseline Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the first working realtime-performance measurement harness for BKMeeting Android so later optimization phases can compare themselves against a stable baseline instead of screenshots and intuition.

**Architecture:** Keep Phase 0 intentionally narrow. Do not optimize the ASR pipeline yet. Instead, add a lightweight perf tracker that can be read by unit tests, instrumentation tests, and adb-driven scripts; wire it into the current sample/live hot path; then create a repo-local PowerShell harness that installs the `cpuCompatDebug` APK, drives `TEST SAMPLE` on the emulator, captures UI/logcat artifacts, and writes an aggregated summary.

**Tech Stack:** Android Java, ONNX Runtime Android, AndroidJUnit4, Robolectric, ADB, PowerShell, Gradle, Gson.

## Execution Note

- Executed on `2026-05-23` against emulator `emulator-5554`
- Benchmark session: `artifacts/perf/20260523-phase0-baseline-112414`
- Current baseline summary:
  - `ttfpMs` median `141`, p95 `199`
  - `finalMs` median `49734`, p95 `50748`
  - `meaningfulPartialCount` median `14`
  - `cumulativeDecodeSteps` median `2515`
  - `decoderSessionRuns` median `12511`

Phase 0 implementation and verification are complete when those artifacts exist and can be regenerated with the repo-local scripts in `tools/perf/`.

---

## Scope Lock

This plan is only for Phase 0. It must not:

- change decode algorithms
- change beam size
- change model selection
- change punctuation policy
- change QNN provider behavior

Phase 0 is complete when we can answer:

- how long did it take to get the first partial?
- how long did it take to get the final result?
- how many meaningful partials were emitted?
- how much work did the current implementation do internally?

without touching a profiler manually.

## Files And Responsibilities

### New perf tracking code

- Create: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
  - immutable snapshot of one run
- Create: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
  - mutable run tracker + static latest-snapshot publication for tests/scripts

### Existing runtime code to instrument

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
  - record feature, encoder, decode, token, timestamp timings and work-volume counters
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
  - expose per-call counters such as decoder/joiner session runs and decode-step count
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
  - mark run start/stop, partial/final emission timestamps, queue depth, dropped frames, and publish final snapshot to logcat

### Tests

- Create: `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`
  - verifies snapshot math and publication behavior
- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
  - verifies sample run emits a usable perf snapshot
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
  - verifies UI-driven sample run also produces a perf snapshot

### Scripts and artifacts

- Create: `tools/perf/run-android-realtime-benchmark.ps1`
  - single command to build/install/launch/tap/capture N runs
- Create: `tools/perf/summarize-android-realtime-benchmark.ps1`
  - aggregates run folders into `summary.json` and `summary.md`
- Create: `artifacts/perf/README.md`
  - documents output folder layout and reading order

### Plan docs

- Modify: `docs/plans/active/2026-05-23-android-realtime-performance-roadmap.md`
  - add a pointer to this dedicated Phase 0 plan

---

## Data Contract For Phase 0

The first implementation must emit at least these fields in `StreamingPerfSnapshot`:

- `runStartedAtMs`
- `firstPartialAtMs`
- `finalResultAtMs`
- `stoppedAtMs`
- `meaningfulPartialCount`
- `duplicatePartialSuppressedCount`
- `featureFramesSeen`
- `cumulativeEncoderFrames`
- `cumulativeValidEncoderSteps`
- `cumulativeDecodeSteps`
- `decoderSessionRuns`
- `joinerSessionRuns`
- `maxQueueDepth`
- `droppedFrameCount`
- `featureMaterializeMsTotal`
- `encoderRunMsTotal`
- `decodeLoopMsTotal`
- `tokenDecodeMsTotal`
- `timestampMsTotal`
- `postProcessMsTotal`
- `partialTotalMsSamples`
- `partialEventOffsetsMs`
- `finalTotalMs`
- `runLabel`

The snapshot should also provide convenience getters or computed exports for:

- `ttfpMs`
- `finalMs`
- `stoppedMs`

## Task 1: Write Perf Tracker Tests First

**Files:**
- Create: `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`

- [ ] **Step 1: Write a failing test for basic run timing**

Test sketch:

```java
@Test
public void snapshot_computesElapsedMetricsFromRecordedEvents() {
    StreamingPerfTracker tracker = new StreamingPerfTracker("sample-run");
    tracker.markRunStarted(1_000L);
    tracker.recordMeaningfulPartial(1_250L, 80L, 32, 8, 8);
    tracker.recordFinalResult(1_900L, 120L, 40, 10, 10);
    tracker.markStopped(2_000L);

    StreamingPerfSnapshot snapshot = tracker.snapshot();

    assertEquals(250L, snapshot.getTtfpMs());
    assertEquals(900L, snapshot.getFinalMs());
    assertEquals(1_000L, snapshot.getStoppedMs());
    assertEquals(1, snapshot.meaningfulPartialCount);
}
```

- [ ] **Step 2: Run the unit test and verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

Expected:

- FAIL because tracker classes do not exist yet

- [ ] **Step 3: Write a failing test for latest-snapshot publication**

Test sketch:

```java
@Test
public void publishLatest_makesSnapshotVisibleToInstrumentationAndScripts() {
    StreamingPerfTracker.clearLatestSnapshot();
    StreamingPerfTracker tracker = new StreamingPerfTracker("publish-test");
    tracker.markRunStarted(100L);
    tracker.markStopped(200L);
    tracker.publishLatest();

    StreamingPerfSnapshot snapshot = StreamingPerfTracker.getLatestSnapshot();
    assertNotNull(snapshot);
    assertEquals("publish-test", snapshot.runLabel);
}
```

- [ ] **Step 4: Run the unit test and verify RED**

Run the same command as Step 2.

Expected:

- FAIL for missing publication behavior

---

## Task 2: Implement Minimal Perf Tracker To Satisfy Unit Tests

**Files:**
- Create: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`

- [ ] **Step 1: Implement immutable snapshot**

Implementation requirements:

- public final fields or read-only accessors
- no Android dependencies
- can serialize to JSON with Gson
- computes:
  - `ttfpMs`
  - `finalMs`
  - `stoppedMs`

- [ ] **Step 2: Implement mutable tracker**

Implementation requirements:

- constructor accepts `runLabel`
- synchronized mutation methods
- static `getLatestSnapshot()` and `clearLatestSnapshot()`
- `publishLatest()` updates the static reference

- [ ] **Step 3: Run the unit tests and verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

Expected:

- PASS

---

## Task 3: Write Failing Android Test For Sample-Run Snapshot

**Files:**
- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`

- [ ] **Step 1: Write a failing instrumentation test**

Test behavior:

- clear latest perf snapshot
- create engine
- initialize default config
- run `speech/sample-1.mp3`
- wait for final result
- assert latest snapshot exists
- assert:
  - `meaningfulPartialCount > 0`
  - `ttfpMs >= 0`
  - `finalMs >= ttfpMs`
  - `cumulativeDecodeSteps >= 0`

- [ ] **Step 2: Run the instrumentation test and verify RED**

Run:

```powershell
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --tests "com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest" --no-daemon
```

Expected:

- FAIL because snapshot is never published by the app runtime yet

---

## Task 4: Instrument The Runtime Hot Path

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`

- [ ] **Step 1: Add tracker ownership to orchestrator**

Implementation notes:

- create one tracker per run
- use stable labels such as:
  - `sample`
  - `live`
- mark:
  - run start
  - queue depth
  - dropped frame count
  - meaningful partial emit
  - duplicate partial suppression
  - final result
  - stopped

- [ ] **Step 2: Add decode-stage timing in inference**

Record:

- feature materialization duration
- encoder duration
- decode loop duration
- token decode duration
- timestamp duration
- per-call totals for partial and final

- [ ] **Step 3: Add work counters in decoder**

Record:

- decode steps executed in the current call
- decoder session runs
- joiner session runs
- valid encoder step count for the current call

- [ ] **Step 4: Publish the final snapshot**

When sample or live run stops:

- call `publishLatest()`
- log one line with a dedicated tag, for example `ASR_PERF`
- log payload should be the snapshot JSON

- [ ] **Step 5: Run the instrumentation test and verify GREEN**

Run:

```powershell
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --tests "com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest" --no-daemon
```

Expected:

- PASS

---

## Task 5: Extend UI Smoke Test To Prove The UI Path Publishes Perf Data

**Files:**
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

- [ ] **Step 1: Write a failing assertion**

After the existing sample-run UI assertions, add:

- `StreamingPerfTracker.getLatestSnapshot()` is non-null
- `meaningfulPartialCount > 0`
- `finalMs > 0`

- [ ] **Step 2: Run the smoke test and verify RED or current failure**

Run:

```powershell
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --tests "com.navis.bkacs.runtime.CpuCompatLaneSmokeTest" --no-daemon
```

Expected:

- if instrumentation from Task 4 is incomplete, FAIL
- once Task 4 is done, it should pass

- [ ] **Step 3: Verify GREEN after runtime instrumentation is complete**

Run the same command again.

Expected:

- PASS

---

## Task 6: Write Benchmark Scripts

**Files:**
- Create: `tools/perf/run-android-realtime-benchmark.ps1`
- Create: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create: `artifacts/perf/README.md`

- [ ] **Step 1: Implement benchmark runner script**

Runner requirements:

- accept:
  - `-Variant`
  - `-Runs`
  - `-Label`
  - optional `-Serial`
  - optional `-SkipBuild`
- default serial should be `emulator-5554`
- build app unless `-SkipBuild`
- install `cpuCompatDebug` APK
- clear logcat
- launch app
- find `btn_test_sample` from UI XML or use a documented fallback coordinate
- tap sample button
- wait until `STOPPED`
- capture:
  - `logcat.txt`
  - `ui-initial.xml`
  - `ui-mid.xml`
  - `ui-final.xml`
  - screenshots
  - parsed `benchmark.json` from the `ASR_PERF` log line

- [ ] **Step 2: Implement summary script**

Summary requirements:

- read multiple run folders
- compute:
  - median `TTFP_MS`
  - median `FINAL_MS`
  - median `STOPPED_MS`
  - median `MEANINGFUL_PARTIAL_COUNT`
  - average `cumulativeEncoderFrames`
  - average `cumulativeDecodeSteps`
- write:
  - `summary.json`
  - `summary.md`

- [ ] **Step 3: Document artifact structure**

`artifacts/perf/README.md` should explain:

- what each file means
- which file to open first
- how later phases compare against Phase 0

---

## Task 7: Capture The First Baseline End-To-End

**Files:**
- Modify: `docs/plans/active/2026-05-23-android-realtime-performance-roadmap.md`

- [ ] **Step 1: Link the roadmap to this Phase 0 plan**

Add a note in the roadmap Phase 0 section pointing to:

- `docs/plans/active/2026-05-23-phase0-realtime-benchmark-baseline.md`

- [ ] **Step 2: Run all Phase 0 verification**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 3 -Label phase0-baseline
```

Expected:

- unit tests PASS
- instrumentation tests PASS
- smoke test PASS
- benchmark summary folder exists under `artifacts/perf/`

- [ ] **Step 3: Review the baseline output**

Minimum required proof:

- `summary.md` exists
- every run produced a `benchmark.json`
- at least one run shows:
  - non-empty partials
  - non-empty final text
  - positive `TTFP_MS`
  - positive `FINAL_MS`

---

## Phase 0 Acceptance Criteria

Phase 0 is accepted only when all of these are true:

- `StreamingPerfTrackerTest` passes.
- `RealtimePerfInstrumentationTest` passes.
- `CpuCompatLaneSmokeTest` passes with perf snapshot assertions enabled.
- The benchmark runner can create at least `3` valid run folders in one invocation.
- The summary script writes `summary.md` and `summary.json`.
- `ASR_PERF` JSON in logcat matches the snapshot consumed by instrumentation tests.
- No UI or transcript behavior regresses relative to the current baseline.

## Explicit Non-Goals

- no performance optimization claims yet
- no NPU claim updates
- no QNN provider tuning
- no model recompilation
- no beam/decode algorithm changes

Phase 0 is done when measurement is trustworthy, not when the app is faster.
