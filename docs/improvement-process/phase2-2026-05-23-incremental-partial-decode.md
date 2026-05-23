# Phase 2 Improvement Report: Incremental Partial Decode

Date: `2026-05-23`
Branch: `qnn-android-official-migration`
Pre-phase checkpoint: `001867d` (`config: gate phase 1 and define phase 2 plan`)

## Goal

Reduce partial decode waste by stopping `decodePartial()` from re-decoding the full segment from timestep `0` on every partial update.

## Scope Implemented

- Added decoder checkpoint support in `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Added partial-decode plan/resume flow in `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Added incremental-path metrics in:
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Extended benchmark summary output in `tools/perf/summarize-android-realtime-benchmark.ps1`
- Added/updated tests in:
  - `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

## Design Outcome

Phase 2 keeps the encoder path conservative: the encoder still reruns on the whole accumulated feature buffer.

The improvement comes from the decoder path:

1. Save beam-search checkpoints every fixed stride.
2. On the next partial, restore the latest checkpoint at or before `lastDecodedTimeStep - overlapSteps`.
3. Re-decode only the tail from that checkpoint onward.
4. Keep full-decode fallback available if resume prerequisites are not met.

This means Phase 2 is not a full streaming rewrite yet, but it removes the biggest remaining repeated work in the shared partial path.

## Commands Run

### RED verification

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

Observed before implementation:

- missing `PartialDecodePlan`
- missing `PartialDecodeAction`
- missing `planPartialDecode(...)`
- missing incremental perf tracker methods/fields

### GREEN + build verification

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
```

### Emulator verification

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

### Benchmark capture

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase2-incremental-partial-decode
```

Output root:

- `artifacts/perf/20260523-phase2-incremental-partial-decode-150337`

### User-style UI verification

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am start -n com.navis.bkacs/.MainActivity
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 exec-out uiautomator dump /dev/tty > .\artifacts\android-ui\20260523-phase2-user-flow\ui-initial.xml
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell input tap 540 580
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 exec-out uiautomator dump /dev/tty > .\artifacts\android-ui\20260523-phase2-user-flow\ui-mid.xml
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 exec-out uiautomator dump /dev/tty > .\artifacts\android-ui\20260523-phase2-user-flow\ui-final.xml
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 logcat -d > .\artifacts\android-ui\20260523-phase2-user-flow\logcat.txt
```

## Results

Baseline reference:

- `artifacts/perf/20260523-phase0-baseline-112414/summary.json`

Phase 2 result:

- `artifacts/perf/20260523-phase2-incremental-partial-decode-150337/summary.json`

### Median metric comparison

| Metric | Phase 0 | Phase 2 | Delta | Change |
| --- | ---: | ---: | ---: | ---: |
| `ttfpMs` | 141 | 152 | +11 | `+7.80%` |
| `finalMs` | 49734 | 40343 | -9391 | `-18.88%` |
| `cumulativeDecodeSteps` | 2515 | 867 | -1648 | `-65.53%` |
| `avgDecodeStepsPerMeaningfulPartial` | 179.64 | 61.93 | -117.71 | `-65.53%` |
| `decoderSessionRuns` | 12511 | 4319 | -8192 | `-65.48%` |
| `joinerSessionRuns` | 12511 | 4319 | -8192 | `-65.48%` |
| `postProcessMsTotal` | 32600 | 32553 | -47 | `-0.14%` |
| `finalTotalMs` | 34456 | 34784 | +328 | `+0.95%` |

### Incremental-path activation

Phase 2 benchmark shows the new path actually activated:

- `partialResumeCount` median: `14`
- `partialReuseHitCount` median: `0`
- `partialFullDecodeFallbackCount` median: `0`
- `resumedDecodeStepsSavedEstimate` median: `1648`
- `avgSavedStepsPerResume` median: `117.71`

Interpretation:

- every meaningful partial in the canonical sample run used checkpoint resume
- no partial had to fall back to full re-decode
- decode work moved from full segment re-walk to tail-only re-decode

## User-Visible QA Result

Artifacts:

- `artifacts/android-ui/20260523-phase2-user-flow/ui-initial.xml`
- `artifacts/android-ui/20260523-phase2-user-flow/ui-mid.xml`
- `artifacts/android-ui/20260523-phase2-user-flow/ui-final.xml`
- `artifacts/android-ui/20260523-phase2-user-flow/initial.png`
- `artifacts/android-ui/20260523-phase2-user-flow/mid.png`
- `artifacts/android-ui/20260523-phase2-user-flow/final.png`
- `artifacts/android-ui/20260523-phase2-user-flow/logcat.txt`

Observed behavior:

- initial UI reached `INITIALIZED`
- after tapping `TEST SAMPLE`, UI reached `RUNNING`
- `tv_realtime` filled with raw partial transcript during execution
- final UI reached `STOPPED`
- `tv_final` contained punctuated output
- `logcat` contained `ASR_PERF` sample with:
  - `partialResumeCount=14`
  - `partialFullDecodeFallbackCount=0`
  - `cumulativeDecodeSteps=867`

## What Improved And What Did Not

Improved clearly:

- decoder/joiner work on partial path
- whole-run completion time measured by `finalMs`
- session run volume for decoder and joiner

Did not improve yet:

- time-to-first-partial
- final punctuation/inference path cost (`finalTotalMs` stayed roughly flat)
- total post-process time

This matches the intended scope of Phase 2: optimize repeated partial decode work, not punctuation or first-partial latency.

## Conclusion

Phase 2 is complete and successful.

Success criteria met:

- `decodePartial()` no longer always re-decodes from timestep `0`
- no-new-work calls still reuse cached results
- benchmark evidence shows a large reduction in decode work
- emulator UI flow still behaves correctly for a normal user path

Recommended next step:

- move to Phase 3 and optimize partial policy/beam cost, because the remaining bottlenecks are now first-partial cost and final punctuation latency rather than repeated tail decode.
