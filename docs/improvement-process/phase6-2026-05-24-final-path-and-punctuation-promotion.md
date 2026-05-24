# Phase 6 Improvement Report: Final Path And Punctuation Promotion

Date: `2026-05-24`
Branch: `main`
Pre-phase checkpoint: `0e18a4d` (`perf: optimize first partial policy`)
Implementation commit: pending at report-writing time

## Goal

Keep the strong `Phase 2 + Phase 3` partial UX, but make final text visible much earlier by:

- publishing a raw final ASR result as soon as ASR finalization completes
- moving punctuation/casing promotion onto a dedicated async path
- measuring raw-final time separately from punctuation-promotion time

## Scope Implemented

- Added `RecognitionEvent.RawFinalResult` in:
  - `app/src/main/java/com/navis/bkacs/asr/api/RecognitionEvent.java`
- Added Phase 6 UI contract fields in:
  - `app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java`
  - `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- Added `enablePhase6` config in:
  - `app/src/main/baseassets/asr_config.json`
  - `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
  - `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Added final-path metrics in:
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
  - `tools/perf/summarize-android-realtime-benchmark.ps1`
- Split raw final and promoted final flow in:
  - `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Added punctuation short-circuit reuse in:
  - `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Added or updated tests in:
  - `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`
  - `app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

## Contract Chosen

Phase 6 chose the explicit no-op policy:

- `RawFinalResult` is always emitted once ASR finalization completes
- `FinalResult` is emitted only when punctuation materially changes the raw final text
- if punctuation is a no-op, the UI keeps the raw final text stable and suppresses the promoted event

This contract is now protected in `AsrViewModelTest`.

## Root Cause Found During Implementation

Phase 6 initially failed on emulator even though raw final metrics were visible.

The failure was not in punctuation runtime initialization. The actual root cause was:

- `flushFinalSegment(false)` on the `VAD END_OF_SEGMENT` path scheduled punctuation promotion
- but the returned `Future<?>` was dropped
- `runExternalFrames()` only waited for the future from the terminal flush
- sample runs therefore published `RawFinalResult`, then logged `ASR_PERF` before promotion had finished

Symptoms that exposed this:

- `rawFinalVisibleMs` was populated
- `punctuationStartedMs`, `punctuationPromotionMs`, and `finalResultAtMs` stayed `-1`
- instrumentation saw only `INITIALIZED -> RUNNING -> STOPPED`

The fix was to register every pending promotion future and drain them in `waitForFinalPromotion(...)`, so the run now waits for any outstanding promotion work before finishing and logging the final snapshot.

## Commands Run

### Build and unit verification

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
```

### Emulator install

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 uninstall com.navis.bkacs
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 uninstall com.navis.bkacs.test
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
```

### Instrumentation verification

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Instrumentation artifacts:

- `artifacts/phase6-verification/realtime-perf-instrumentation.txt`
- `artifacts/phase6-verification/realtime-perf-logcat.txt`
- `artifacts/phase6-verification/cpucompat-smoke.txt`
- `artifacts/phase6-verification/cpucompat-smoke-logcat.txt`

### Benchmark capture

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SkipInstall -SessionLabel phase6-final-path
```

Benchmark output root:

- `artifacts/perf/20260524-phase6-final-path-110419`

## User-Style Emulator QA

The benchmark harness still drove the app like a user:

- launch `com.navis.bkacs/.MainActivity`
- tap `TEST SAMPLE` through `adb shell input tap`
- capture `ui-initial`, `ui-mid`, and `ui-final`
- capture full `logcat`

Representative run:

- `artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-initial.xml`
- `artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-mid.xml`
- `artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-final.xml`
- `artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-initial.png`
- `artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-mid.png`
- `artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-final.png`

Observed UI contract on `run-01`:

- `ui-mid.xml` shows `tv_state=RUNNING`
- `tv_realtime` contains the raw uppercase ASR transcript
- `tv_final` is still empty at that midpoint
- `ui-final.xml` shows `tv_state=STOPPED`
- `tv_final` contains the promoted punctuated/cased sentence
- `tv_last_error` stays empty

This proves the app still behaves correctly in a user-driven emulator flow after the Phase 6 changes.

## Metric Baselines Used For Comparison

Phase 3 reference report:

- `docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md`

Phase 3 median reference numbers used here:

- `ttfpMs = 78`
- `finalMs = 33541`
- `meaningfulPartialCount = 14`
- `postProcessMsTotal = 29340`
- `finalTotalMs = 31094`

Phase 6 benchmark summary:

- `artifacts/perf/20260524-phase6-final-path-110419/summary.md`

## Median Metric Comparison

| Metric | Phase 3 | Phase 6 | Delta | Change |
| --- | ---: | ---: | ---: | ---: |
| `ttfpMs` | 78 | 271 | +193 | `+247.44%` |
| `finalMs` | 33541 | 43572 | +10031 | `+29.91%` |
| `meaningfulPartialCount` | 14 | 13 | -1 | `-7.14%` |
| `postProcessMsTotal` | 29340 | 37399 | +8059 | `+27.47%` |
| `finalTotalMs` | 31094 | 40160 | +9066 | `+29.16%` |
| `rawFinalVisibleMs` | n/a | 6164 | n/a | n/a |
| `rawFinalTotalMs` | n/a | 2777 | n/a | n/a |
| `punctuationPromotionMs` | n/a | 37399 | n/a | n/a |
| `finalPromotionChangedTextCount` | n/a | 1 | n/a | n/a |
| `finalPromotionNoopCount` | n/a | 0 | n/a | n/a |

## What Improved

### 1. Final path is now split honestly

Phase 6 now exposes:

- when raw final becomes visible
- how long ASR finalization itself took
- how long punctuation promotion took
- whether punctuation actually changed the text

This removes the ambiguity that existed before, where `finalMs` hid both ASR finalization and punctuation together.

### 2. Raw final becomes visible much earlier than the old punctuated final

Using the old Phase 3 `finalMs` as the reference user-visible final:

- old Phase 3 `finalMs` median: `33541ms`
- Phase 6 `rawFinalVisibleMs` median: `6164ms`

That is a reduction of:

- `27377ms`
- `-81.62%`

So the user can now see a usable final result dramatically earlier, even though punctuation still finishes much later.

### 3. Promotion materially changed the sample output

`finalPromotionChangedTextCount = 1` and `finalPromotionNoopCount = 0` on every benchmark run.

That means punctuation was still doing meaningful work on the canonical sample, so keeping promotion enabled in the final path is still justified.

## What Regressed

Phase 6 did **not** meet the full success gate from the plan.

The regressions are real:

- `ttfpMs` regressed badly
- `finalMs` regressed badly
- `meaningfulPartialCount` dropped from `14` to `13`
- `postProcessMsTotal` increased
- `punctuatedFinalVisibleMs` is effectively the same as `finalMs`, and it is now worse than the old baseline

So Phase 6 should **not** replace the `Phase 2 + Phase 3` baseline as the default performance stack yet.

## Interpretation

Phase 6 is a **contract success** but a **baseline-latency failure**.

What it successfully proved:

- raw final publication works
- async promotion works
- stale promotion is guarded by run/finalization identity
- instrumentation and user-style QA stay green
- the benchmark can now split final-path cost honestly

What it did **not** prove:

- that the new two-stage final path is already faster overall
- that punctuation has been moved fully off the practical user-visible critical path
- that `Phase 6` should be enabled as the default baseline without further follow-up

## Recommended Follow-up

Use the Phase 6 code and observability as a base, but do not treat it as “done”.

The next iteration should focus on:

1. preserving the raw-final win
2. avoiding `ttfp` regression entirely
3. deciding whether `STOPPED` should wait for promotion, or whether stop/final-promotion should be decoupled further
4. moving into `Phase 7` model/artifact experiments only after the app-contract cost is better understood

## Conclusion

Phase 6 is implemented and verified, but it is only a partial success.

The good news:

- it delivers the architectural split we wanted
- it makes raw-final timing visible
- it proves promoted final updates still work correctly on emulator

The limiting truth:

- as a total latency stack, it is worse than the existing `Phase 2 + Phase 3` baseline

So the correct current stance is:

- keep the implementation
- keep the observability
- do **not** claim Phase 6 as the new default baseline yet
- use the new metrics to drive the next round of optimization
