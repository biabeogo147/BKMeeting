# Phase 5 Baseline (Phase 4 Disabled)

## Context

- Date: `2026-05-23`
- Default inference toggles:
  - `enablePhase1=false`
  - `enablePhase2=true`
  - `enablePhase3=true`
  - `enablePhase4=false`
- Benchmark artifact:
  - `artifacts/perf/20260523-phase5-baseline-phase4off-231704`

## Commands Run

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 uninstall com.navis.bkacs
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 uninstall com.navis.bkacs.test
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase5-baseline-phase4off
```

## Result

- Build: pass
- `RealtimePerfInstrumentationTest`: pass
- `CpuCompatLaneSmokeTest`: pass
- Benchmark runs: `3/3` completed successfully

## Benchmark Summary

Median values from `summary.json`:

| Metric | Median |
| --- | ---: |
| `ttfpMs` | `167` |
| `firstPartialTotalMs` | `72` |
| `partialTotalMsP95` | `324` |
| `finalMs` | `40116` |
| `cumulativeDecodeSteps` | `860` |
| `decoderSessionRuns` | `1720` |
| `joinerSessionRuns` | `2132` |
| `postProcessMsTotal` | `34531` |
| `finalTotalMs` | `36967` |

Additional observations:

- `meaningfulPartialCount` stayed flat at `13`
- `partialResumeCount` stayed flat at `13`
- `partialFullDecodeFallbackCount` stayed at `0`
- `partialDecodeBacklogMax` stayed at `0`
- `partialDecodeCoalescedCount` stayed at `0`

## Interpretation

This is the official comparison point for Phase 5. With Phase 4 disabled, the current stable path already has:

- good first-partial cost relative to earlier phases
- no async backlog/coalescing noise in the benchmark
- a large remaining final-path cost dominated by `postProcessMsTotal`

Phase 5 should now target Java-side copy and allocation churn without changing decode policy defaults or reintroducing Phase 4 scheduling complexity.
