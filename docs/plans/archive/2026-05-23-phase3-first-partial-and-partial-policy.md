# Phase 3 First Partial And Partial Policy Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reduce time-to-first-partial and per-partial CPU decode cost after Phase 2, without giving back the decode-tail savings or regressing final transcript quality.

**Architecture:** Phase 2 already removed the biggest repeated tail work by resuming partial decode from checkpoints. Phase 3 should now spend quality budget selectively: add first-partial-specific measurement, split partial policy from final policy, and cut repeated CPU-side decoder/joiner work via cheaper partial mode and suffix-aware caching. Final punctuation optimization stays out of scope for this phase.

**Tech Stack:** Android Java, ONNX Runtime Android, JUnit4, Android instrumentation, ADB, PowerShell benchmark helpers, emulator-based QA.

---

## Why Phase 3 Exists

Phase 2 result:

- `TTFP_MS_MEDIAN = 152`
- `FINAL_MS_MEDIAN = 40343`
- `CUMULATIVE_DECODE_STEPS_MEDIAN = 867`
- `AVG_DECODE_STEPS_PER_MEANINGFUL_PARTIAL = 61.93`
- `DECODER_SESSION_RUNS_MEDIAN = 4319`
- `PARTIAL_RESUME_COUNT_MEDIAN = 14`
- `PARTIAL_FULL_DECODE_FALLBACK_COUNT_MEDIAN = 0`

Interpretation:

- tail re-decode waste is now under control
- the next bottleneck is not "decode from timestep 0 again"
- the next bottleneck is "how expensive the first meaningful partial still is" and "how much CPU-side decoder/joiner work each partial still does"

That means Phase 3 should explicitly pull in these improvements:

- first-partial-specific metrics
- separate `partial` vs `final` decode policy
- cheaper partial beam/greedy mode
- decoder suffix cache and tensor reuse

These items should **not** be pulled into Phase 3:

- punctuation/final post-process redesign
- ingest/decode executor split
- DSP/allocation refactor

Those remain later phases so this phase stays attributable and benchmarkable.

## Scope Lock

Phase 3 must not:

- change model assets
- change QNN provider options
- change punctuation placement
- remove Phase 2 fallback behavior
- remove `enablePhase2`

Phase 3 is complete only when:

- first-partial metrics exist in benchmark output
- partial path is cheaper than Phase 2 by policy, not just by resume
- Phase 2 checkpoint resume still activates
- final transcript fixtures remain green

## Starting Point

Reference artifacts:

- Phase 2 report: `docs/improvement-process/phase2-2026-05-23-incremental-partial-decode.md`
- Phase 2 benchmark: `artifacts/perf/20260523-phase2-incremental-partial-decode-150337/summary.json`

Active baseline toggles expected before starting:

```json
"inference": {
  "enablePhase1": false,
  "enablePhase2": true
}
```

## Files And Responsibilities

### Runtime / policy

- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`

### Tests

- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

### Benchmark / reporting

- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create after completion: `docs/improvement-process/phase3-<date>-first-partial-and-partial-policy.md`

---

## Task 0: Freeze The Phase 2 Baseline

- [ ] **Step 1: Confirm config toggles**

Verify `app/src/main/baseassets/asr_config.json` still has:

```json
"enablePhase1": false,
"enablePhase2": true
```

- [ ] **Step 2: Rehydrate Phase 2 summary if needed**

Run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1 -RunRoot .\artifacts\perf\20260523-phase2-incremental-partial-decode-150337
```

Expected:

- `summary.json` and `summary.md` remain present and readable

---

## Task 1: Add First-Partial Metrics Before Optimizing

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`

- [ ] **Step 1: Write the failing test for first-partial metrics presence**

Add assertions that the snapshot exposes at least:

- `firstPartialDecodeSteps`
- `firstPartialDecoderSessionRuns`
- `firstPartialTotalMs`

- [ ] **Step 2: Run the targeted test to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

Expected:

- failure because the new first-partial fields do not exist yet

- [ ] **Step 3: Add minimal runtime counters**

Record only the first meaningful partial decode call in a run.

- [ ] **Step 4: Surface first-partial metrics in summary output**

Add aggregate stats for:

- `firstPartialTotalMs`
- `firstPartialDecodeSteps`
- `firstPartialDecoderSessionRuns`

- [ ] **Step 5: Re-run the targeted test to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

---

## Task 2: Introduce Separate Partial And Final Decode Policy

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`

- [ ] **Step 1: Write the failing config test**

Add config coverage for:

- `partialBeamSize`
- `finalBeamSize`
- `partialDecodeMode`

- [ ] **Step 2: Run the targeted config tests to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.AsrConfigLoaderTest" --no-daemon
```

Expected:

- failure because the new fields do not exist yet

- [ ] **Step 3: Add the new config fields with safe defaults**

Recommended defaults:

- `partialBeamSize = 1`
- `finalBeamSize = 5`
- `partialDecodeMode = "BEAM"`

Note:

- keep `partialDecodeMode` extensible so `GREEDY` can be added without reworking the schema

- [ ] **Step 4: Thread the policy into decodePartial vs finalizeSegment**

Rules:

- partial path uses cheap policy
- final path keeps current quality policy
- Phase 2 resume logic remains active when `enablePhase2=true`

- [ ] **Step 5: Re-run the targeted config tests to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.AsrConfigLoaderTest" --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --no-daemon
```

---

## Task 3: Add Decoder Suffix Cache And Tensor Reuse

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`

- [ ] **Step 1: Write the failing test for suffix-cache reuse**

Contract:

- repeated partials that hit the same token suffix should reduce decoder-session work

- [ ] **Step 2: Run the targeted test to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --no-daemon
```

Expected:

- failure because suffix-cache behavior is not implemented yet

- [ ] **Step 3: Cache decoder outputs by the effective suffix actually used by `runDecoder()`**

Current decoder only uses the last `2` tokens, so Phase 3 should cache at exactly that granularity first.

- [ ] **Step 4: Reuse joiner inputs/tensors where the suffix is unchanged**

Do not introduce broad object pools yet; keep the cache small and local to the decoder.

- [ ] **Step 5: Re-run the targeted test to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --no-daemon
```

---

## Task 4: Tune First-Partial Scheduling Without Hiding Regressions

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

- [ ] **Step 1: Add a first-partial policy guard**

Phase 3 can adjust only:

- minimum new feature frames before the first partial
- partial emission interval for first partial vs later partials

- [ ] **Step 2: Keep sample/live semantics explicit**

Do not collapse:

- sample throttled mode
- live realtime mode

- [ ] **Step 3: Re-verify partial-before-final behavior**

Run:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Expected:

- both tests green
- partial still appears before final

---

## Task 5: Benchmark And Report Phase 3

**Files:**

- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create after completion: `docs/improvement-process/phase3-<date>-first-partial-and-partial-policy.md`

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
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase3-first-partial-policy
```

- [ ] **Step 4: Write the improvement report**

Include:

- exact commands run
- new counters and what they mean
- median deltas vs Phase 2
- whether `enablePhase2=true` remained active

## Phase 3 Success Gate

Compared with `artifacts/perf/20260523-phase2-incremental-partial-decode-150337/summary.json`:

- `TTFP_MS_MEDIAN` drops by at least `15%`
- `FIRST_PARTIAL_TOTAL_MS_MEDIAN` drops by at least `20%`
- `AVG_DECODE_STEPS_PER_MEANINGFUL_PARTIAL` drops by at least `25%`
- `DECODER_SESSION_RUNS_MEDIAN` drops by at least `20%`
- `PARTIAL_RESUME_COUNT_MEDIAN` stays `> 0`
- `PARTIAL_FULL_DECODE_FALLBACK_COUNT_MEDIAN` stays `0`
- `MEANINGFUL_PARTIAL_COUNT_MEDIAN` does not regress

## Allowed Regression Band

- `FINAL_MS_MEDIAN` may regress by at most `5%`
- `FINAL_TOTAL_MS_MEDIAN` may regress by at most `5%`

## Expected Outcome

After this phase, the remaining performance problem should be clearly narrowed to either:

- ingest/decode scheduling and backlog
- punctuation/final path cost
- DSP/allocation churn

At that point the roadmap can move to the next phase with less ambiguity than Phase 2 left behind.
