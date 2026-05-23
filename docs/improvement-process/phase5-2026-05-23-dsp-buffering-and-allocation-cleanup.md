# Phase 5 DSP, Buffering, And Allocation Cleanup

## Scope

Phase 5 targeted Java-side copy/allocation churn on the stable `enablePhase4=false` baseline without changing decode policy defaults or model artifacts.

Implemented areas:

- primitive segment audio buffering in `StreamingInferenceEngine`
- reusable DSP scratch buffers in `LogMelFeatureExtractor`
- safer live-audio frame ownership in `MicrophoneCapturer`
- new perf counters for audio-copy and feature-extract work

Reference baseline:

- `docs/improvement-process/phase5-baseline-2026-05-23-phase4off.md`
- `artifacts/perf/20260523-phase5-baseline-phase4off-231704`

Phase 5 artifact:

- `artifacts/perf/20260523-phase5-dsp-buffering-233708`

## Commands Run

### Targeted RED/GREEN loops

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.audio.ShortRingBufferTest" --tests "com.navis.bkacs.asr.model.StreamingInferenceEngineJavaTest" --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.audio.LogMelFeatureExtractorParityTest" --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.audio.MicrophoneCapturerFrameCopyTest" --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

### Full verification

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase5-dsp-buffering
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1 -RunRoot 'D:\DS-AI\BKMeeting-Research\BKMeeting\artifacts\perf\20260523-phase5-baseline-phase4off-231704'
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1 -RunRoot 'D:\DS-AI\BKMeeting-Research\BKMeeting\artifacts\perf\20260523-phase5-dsp-buffering-233708'
```

## Code Changes

### Task 1: Primitive segment buffering

- Added `app/src/main/java/com/navis/bkacs/asr/audio/ShortRingBuffer.java`
- Replaced boxed `List<Short>` buffering in `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Added tests:
  - `app/src/test/java/com/navis/bkacs/asr/audio/ShortRingBufferTest.java`
  - expanded `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceEngineJavaTest.java`

Outcome:

- removed boxing and front-removal shifting from the segment audio path
- preserved chunk-drain behavior and sample-buffer remainder semantics

### Task 2: DSP scratch reuse

- Refactored `app/src/main/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractor.java`
- Added `app/src/test/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractorParityTest.java`

Outcome:

- PCM normalization scratch is reused across calls
- power-spectrum and mel-energy scratch buffers are reused per frame
- output parity stayed within tight tolerance against a reference implementation

### Task 3: Microphone frame ownership cleanup

- Refactored `app/src/main/java/com/navis/bkacs/asr/audio/MicrophoneCapturer.java`
- Added `app/src/test/java/com/navis/bkacs/asr/audio/MicrophoneCapturerFrameCopyTest.java`

Outcome:

- full reads now transfer ownership of the capture buffer to `AudioFrame`
- short reads still copy only the exact populated window
- this removes `System.arraycopy` from the common full-read case while keeping frame ownership safe

### Task 4: Phase 5 observability

- Extended:
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
  - `tools/perf/summarize-android-realtime-benchmark.ps1`
- Tightened instrumentation assertions in:
  - `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

New metrics:

- `audioChunkCopyMsTotal`
- `featureExtractMsTotal`
- `featureExtractCallCount`
- `avgFeatureExtractMsPerCall`

## Verification Result

- `:app:testCpuCompatDebugUnitTest`: pass
- `RealtimePerfInstrumentationTest`: pass
- `CpuCompatLaneSmokeTest`: pass
- emulator benchmark runs: `3/3` pass
- `git diff --check`: clean

## Benchmark Comparison

Median comparison between:

- baseline: `artifacts/perf/20260523-phase5-baseline-phase4off-231704`
- phase 5: `artifacts/perf/20260523-phase5-dsp-buffering-233708`

| Metric | Baseline Median | Phase 5 Median | Delta |
| --- | ---: | ---: | ---: |
| `ttfpMs` | `167` | `159` | `-4.79%` |
| `firstPartialTotalMs` | `72` | `72` | `0.00%` |
| `partialTotalMsP95` | `324` | `332` | `+2.47%` |
| `finalMs` | `40116` | `39657` | `-1.14%` |
| `postProcessMsTotal` | `34531` | `33989` | `-1.57%` |
| `finalTotalMs` | `36967` | `36572` | `-1.07%` |
| `encoderRunMsTotal` | `2418` | `2428` | `+0.41%` |
| `decodeLoopMsTotal` | `2764` | `2839` | `+2.71%` |
| `meaningfulPartialCount` | `13` | `13` | `0.00%` |
| `decoderSessionRuns` | `1720` | `1720` | `0.00%` |

Phase-5-only observability introduced during this phase:

| Metric | Phase 5 Median |
| --- | ---: |
| `audioChunkCopyMsTotal` | `2.27` |
| `featureExtractMsTotal` | `224.21` |
| `featureExtractCallCount` | `86` |
| `avgFeatureExtractMsPerCall` | `2.61` |

Important note:

- the fresh Task 0 baseline was captured before the new Phase 5 counters existed
- regenerated baseline summaries therefore show `0` for the new metrics only as compatibility placeholders, not as real measured zero-cost work

## Interpretation

Phase 5 is a **partial win**, not a clean across-the-board victory.

What improved:

- `TTFP` improved modestly
- `finalMs` and `finalTotalMs` improved modestly
- the shared CPU path is structurally cleaner and easier to reason about
- Phase 5 adds the missing observability needed for future CPU-path work

What did not improve enough:

- `partialTotalMsP95` regressed slightly
- `decodeLoopMsTotal` was effectively flat to slightly worse
- the benchmark does not show a decisive latency drop large enough to claim the full Phase 5 success gate

Why that matters:

- Tasks 1 and 2 successfully reduced obvious Java churn
- Task 3 is mainly a live-microphone path improvement and is not heavily exercised by the offline sample benchmark
- most remaining latency is still dominated by decode and post-process work, not just buffering/copy overhead

## Conclusion

Phase 5 is worth keeping because it:

- removes legacy boxed buffering debt
- makes DSP scratch behavior explicit and test-protected
- improves live-audio frame ownership hygiene
- establishes new observability that later phases can optimize against

But Phase 5 should **not** be treated as the final realtime answer. The next phase should focus on the heavier remaining costs that still dominate the sample harness:

- decode-loop cost per partial
- post-process/finalization cost
- possibly a renewed scheduling experiment only after the per-partial workload is cheaper
