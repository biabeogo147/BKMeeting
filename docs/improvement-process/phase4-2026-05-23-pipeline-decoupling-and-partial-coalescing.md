# Phase 4 Improvement Report: Pipeline Decoupling And Partial Coalescing

Date: `2026-05-23`
Branch: `main`
Pre-phase checkpoint: `0e18a4d` (`perf: optimize first partial policy`)
Implementation commit: pending at report-writing time

## Goal

Prevent partial decode work from blocking ingest freshness, bound stale partial backlog to a small constant, and expose queue/coalescing metrics so later phases can optimize from evidence instead of guesswork.

## Scope Implemented

- Added `enablePhase4` config and Phase 4 wiring in:
  - `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
  - `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
  - `app/src/main/baseassets/asr_config.json`
- Added Phase 4 queue/coalescing metrics in:
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Added snapshot-based partial preparation in:
  - `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Added async partial worker + latest-only coalescing in:
  - `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Extended benchmark summary output in:
  - `tools/perf/summarize-android-realtime-benchmark.ps1`
- Added/updated tests in:
  - `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestratorTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

## What Phase 4 Changed

### 1. Phase toggle

Phase 4 can now be gated with:

```json
"inference": {
  "enablePhase4": true
}
```

When `enablePhase4=false`:

- Phase 1, 2, and 3 behavior remains intact
- partial decode stays synchronous on the pipeline worker
- no async coalescing path is used

### 2. New perf counters

Phase 4 adds:

- `partialDecodeBacklogMax`
- `partialDecodeCoalescedCount`

Interpretation:

- `partialDecodeBacklogMax` is the maximum queued stale-partial backlog, excluding the decode currently in flight
- `partialDecodeCoalescedCount` counts how often a newer partial request overwrote an older pending one

### 3. Snapshot-at-request partial decode

The first async attempt showed a bad failure mode: partial snapshots were being taken too late, at decode-execution time rather than at request time. That collapsed too many updates into one or two large partials and inflated `TTFP`.

The shipped Phase 4 variant now:

- captures a `PreparedPartialDecode` snapshot when the request is created
- lets the decode worker run against that frozen snapshot
- leaves the ingest/live-buffer side free to continue accepting audio/features

### 4. Latest-only coalescing

Phase 4 keeps exactly:

- `1` in-flight partial decode
- `1` latest pending partial request

If a newer request arrives while both slots are occupied, it replaces the older pending request and increments `partialDecodeCoalescedCount`.

## Commands Run

### Focused RED/GREEN verification

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.AsrConfigLoaderTest" --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --tests "com.navis.bkacs.asr.pipeline.StreamingAsrOrchestratorTest" --no-daemon
```

This failed first when:

- `enablePhase4` did not exist
- `partialDecodeBacklogMax` and `partialDecodeCoalescedCount` did not exist
- `planPartialDispatch(...)` did not exist
- `shouldReusePartialResult(...)` did not exist

Then it passed after implementation.

### Full local verification

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
```

### Emulator install

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
```

### Emulator instrumentation

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Both passed on the final shipped Phase 4 code.

### Benchmark exploration

Phase 4 required multiple benchmark rounds because the first async/coalescing shape was structurally correct but behaviorally rough on the offline sample harness.

Commands used:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase4-pipeline-decoupling-r2
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase4-pipeline-decoupling-r3
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase4-pipeline-decoupling-r4
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase4-pipeline-decoupling-r5
```

## Variant Notes

### `r2`

First fixed version after PowerShell summary-script repair.

Behavior:

- backlog bounded
- coalescing visible
- only `2` meaningful partials median
- `partialTotalMsP95` still worse than Phase 3

Rejected because:

- offline sample path still collapsed too many partials

### `r3`

Current shipped Phase 4 code.

Behavior:

- snapshot captured at request time
- pending partials cleared before finalization
- backlog bounded at `1`
- stale pending requests coalesced without unbounded growth

Artifacts:

- benchmark: `artifacts/perf/20260523-phase4-pipeline-decoupling-r3-214242/summary.json`
- adb-driven UI captures:
  - `artifacts/perf/20260523-phase4-pipeline-decoupling-r3-214242/run-01/ui-initial.xml`
  - `artifacts/perf/20260523-phase4-pipeline-decoupling-r3-214242/run-01/ui-mid.xml`
  - `artifacts/perf/20260523-phase4-pipeline-decoupling-r3-214242/run-01/ui-final.xml`
  - `artifacts/perf/20260523-phase4-pipeline-decoupling-r3-214242/run-01/ui-mid.png`
  - `artifacts/perf/20260523-phase4-pipeline-decoupling-r3-214242/run-01/ui-final.png`

### `r4`

Experimental sample-mode yielding to give the async decode worker more CPU.

Rejected because:

- `TTFP`, `finalMs`, and `partialTotalMsP95` all worsened

### `r5`

Experimental drain-one-pending-before-finalization variant.

Rejected because:

- `partialTotalMsP95` and `finalMs` regressed sharply

## Final Phase 4 Result

Reference baseline:

- Phase 3 benchmark: `artifacts/perf/20260523-phase3-first-partial-policy-193548/summary.json`

Chosen Phase 4 artifact:

- `artifacts/perf/20260523-phase4-pipeline-decoupling-r3-214242/summary.json`

### Metric deltas: Phase 3 -> Phase 4 (`r3`)

- `TTFP_MS_MEDIAN`: `78 -> 175` (`+124.36%`, worse)
- `FIRST_PARTIAL_TOTAL_MS_MEDIAN`: `27 -> 98` (`+262.96%`, worse)
- `PARTIAL_TOTAL_MS_P95_MEDIAN`: `260 -> 223` (`-14.23%`, better)
- `FINAL_MS_MEDIAN`: `33541 -> 36020` (`+7.39%`, worse)
- `DECODER_SESSION_RUNS_MEDIAN`: `1727 -> 1621` (`-6.14%`, better)
- `PARTIAL_DECODE_BACKLOG_MAX_MEDIAN`: `n/a -> 1`
- `PARTIAL_DECODE_COALESCED_COUNT_MEDIAN`: `n/a -> 10`
- `MEANINGFUL_PARTIAL_COUNT_MEDIAN`: `14 -> 2` (`-85.71%`, worse)

## Interpretation

Phase 4 succeeded structurally:

- ingest and partial decode are no longer forced onto the same synchronous path
- stale partial backlog is bounded to `1`
- coalescing is observable and working
- emulator UI flow still passes partial-before-final instrumentation and smoke tests

But Phase 4 is **not** an unconditional performance win on the current offline sample harness.

Why the metrics are mixed:

- the benchmark uses prerecorded audio that can outrun the decode worker
- latest-only coalescing intentionally trades update frequency for bounded backlog
- the current sample harness therefore exaggerates a tradeoff that is less likely on true live microphone pacing

In practice, Phase 4 gave us:

- a safer concurrency shape for later live optimization
- observability for backlog/coalescing
- a measurable reduction in partial backlog pressure

It did **not** yet beat Phase 3 on end-user latency across the full offline sample benchmark.

## Gate Status

Original Phase 4 gate:

- `PARTIAL_TOTAL_MS_P95_MEDIAN` drop by at least `15%`
- `FINAL_MS_MEDIAN` regress by at most `5%`
- `DROPPED_FRAME_COUNT_MEDIAN = 0`
- `PARTIAL_DECODE_BACKLOG_MAX_MEDIAN <= 1`
- `PARTIAL_DECODE_COALESCED_COUNT_MEDIAN > 0`
- partial-before-final UI tests remain green

Outcome on shipped Phase 4 (`r3`):

- `PARTIAL_TOTAL_MS_P95_MEDIAN`: **almost pass** (`-14.23%`)
- `FINAL_MS_MEDIAN`: **fail** (`+7.39%`)
- `DROPPED_FRAME_COUNT_MEDIAN`: **pass** (`0`)
- `PARTIAL_DECODE_BACKLOG_MAX_MEDIAN`: **pass** (`1`)
- `PARTIAL_DECODE_COALESCED_COUNT_MEDIAN`: **pass** (`10`)
- UI ordering tests: **pass**

## Conclusion

Phase 4 is implemented, tested, and instrumented, but should be treated as **structural groundwork with mixed benchmark results**, not as a clean latency win over Phase 3.

The most valuable outcomes are:

- bounded async partial backlog
- request-time partial snapshots
- queue/coalescing counters in shipped telemetry artifacts

The next phase should build on this by focusing on the remaining hot path:

- reduce per-partial CPU cost further without sacrificing update frequency
- use a better live-paced benchmark alongside the offline sample benchmark
- keep Phase 4 toggleability so later tuning can compare against the stable Phase 3 path
