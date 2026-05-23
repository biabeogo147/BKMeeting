# Phase 3 Improvement Report: First Partial And Partial Policy

Date: `2026-05-23`
Branch: `main`
Pre-phase checkpoint: `5b3e809` (`config: add phase2 toggle and phase3 plan`)
Implementation commit: pending at report-writing time

## Goal

Reduce time-to-first-partial and CPU-side per-partial cost after Phase 2, without regressing transcript quality or disabling the Phase 2 checkpoint-resume path.

## Scope Implemented

- Added `enablePhase3` config and Phase 3 decode-policy fields in:
  - `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
  - `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
  - `app/src/main/baseassets/asr_config.json`
- Added first-meaningful-partial metrics in:
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
  - `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Added partial-vs-final decode policy and decoder suffix cache in:
  - `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
  - `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Tuned first-partial scheduling in:
  - `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Extended benchmark output in:
  - `tools/perf/summarize-android-realtime-benchmark.ps1`
- Added/updated tests in:
  - `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`
  - `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

## What Phase 3 Changed

### 1. Feature toggle

Phase 3 can now be toggled with:

```json
"inference": {
  "enablePhase3": true
}
```

When `enablePhase3=false`:

- Phase 2 resume remains active if `enablePhase2=true`
- partial/final decode policy split is disabled
- partial path falls back to the pre-Phase-3 decode-policy behavior

### 2. First-partial observability

Phase 2 showed `TTFP` was still the biggest user-facing gap, but the benchmark did not expose the actual cost of the first meaningful partial. Phase 3 adds:

- `firstPartialTotalMs`
- `firstPartialDecodeSteps`
- `firstPartialDecoderSessionRuns`
- `firstPartialJoinerSessionRuns`
- `partialTotalMsP95`

### 3. Partial-vs-final decode policy

Phase 3 stops spending the same quality budget on partial and final paths:

- partial path uses configurable cheap policy
- final path keeps quality-oriented beam search

Default Phase 3 settings:

- `partialBeamSize = 1`
- `finalBeamSize = 5`
- `partialDecodeMode = "BEAM"`

Even with `"BEAM"`, `partialBeamSize=1` effectively makes partial decoding much cheaper than final decoding.

### 4. Decoder suffix cache

The transducer decoder currently uses only the last `2` tokens as decoder input. Phase 3 caches decoder outputs by exactly that effective suffix:

- empty -> `0:0`
- single token `7` -> `0:7`
- suffix `8,9` -> `8:9`

This reduces redundant decoder session invocations when token suffixes repeat across partial updates.

### 5. First-partial scheduling

Phase 3 gives the first partial a cheaper launch policy:

- sample mode:
  - first partial interval reduced from the previous `1000ms`-equivalent gate to `400ms`
  - first partial feature delta reduced from `8` to `4`
- live mode:
  - first partial interval capped to `120ms`

Later partials still use the existing throttling rules.

## Commands Run

### Focused RED/GREEN verification

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.AsrConfigLoaderTest" --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --no-daemon
```

This failed first when the new fields and helpers were missing, then passed after implementation.

### Full local verification

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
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
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase3-first-partial-policy
```

Output root:

- `artifacts/perf/20260523-phase3-first-partial-policy-193548`

## Baseline References

Phase 2 comparison baseline:

- `artifacts/perf/20260523-phase2-incremental-partial-decode-150337/summary.json`

Phase 3 result:

- `artifacts/perf/20260523-phase3-first-partial-policy-193548/summary.json`

## Median Metric Comparison

| Metric | Phase 2 | Phase 3 | Delta | Change |
| --- | ---: | ---: | ---: | ---: |
| `ttfpMs` | 152 | 78 | -74 | `-48.68%` |
| `finalMs` | 40343 | 33541 | -6802 | `-16.86%` |
| `decoderSessionRuns` | 4319 | 1727 | -2592 | `-60.01%` |
| `joinerSessionRuns` | 4319 | 2139 | -2180 | `-50.47%` |
| `postProcessMsTotal` | 32553 | 29340 | -3213 | `-9.87%` |
| `finalTotalMs` | 34784 | 31094 | -3690 | `-10.61%` |
| `meaningfulPartialCount` | 14 | 14 | 0 | `0%` |
| `partialResumeCount` | 14 | 14 | 0 | `0%` |
| `partialFullDecodeFallbackCount` | 0 | 0 | 0 | `0%` |

New metrics introduced in Phase 3:

| Metric | Phase 3 Median |
| --- | ---: |
| `firstPartialTotalMs` | 27 |
| `firstPartialDecodeSteps` | 6 |
| `firstPartialDecoderSessionRuns` | 3 |
| `firstPartialJoinerSessionRuns` | 6 |
| `partialTotalMsP95` | 260 |

## Important Interpretation

One planned comparison did **not** move:

- `avgDecodeStepsPerMeaningfulPartial` stayed `61.93`

This is not a Phase 3 failure in the runtime sense. It exposes a metric limitation:

- `decodeSteps` counts **timesteps processed**
- Phase 3 mainly reduced **cost per timestep** and **decoder-session work per timestep**
- therefore `decoderSessionRuns`, `joinerSessionRuns`, `firstPartialTotalMs`, and `ttfpMs` are the better indicators for this phase than raw decode-step count

This is useful for the next phase: `avgDecodeStepsPerMeaningfulPartial` is still good for structural incremental-decode work, but it is no longer the main metric once partial beam/policy optimization begins.

## Success Gate Review

### Clearly passed

- `TTFP_MS_MEDIAN` dropped far more than the `15%` target
- `DECODER_SESSION_RUNS_MEDIAN` dropped far more than the `20%` target
- `PARTIAL_RESUME_COUNT_MEDIAN` stayed `> 0`
- `PARTIAL_FULL_DECODE_FALLBACK_COUNT_MEDIAN` stayed `0`
- `MEANINGFUL_PARTIAL_COUNT_MEDIAN` did not regress
- `FINAL_MS_MEDIAN` improved instead of regressing

### Partially constrained by new observability

- `FIRST_PARTIAL_TOTAL_MS_MEDIAN` now exists and is low (`27ms`), but there was no direct Phase 2 median for this metric because Phase 2 did not publish it

### Metric that did not move

- `AVG_DECODE_STEPS_PER_MEANINGFUL_PARTIAL` stayed flat because Phase 3 optimized decoder policy and cache reuse, not timestep count

## Functional Result On Emulator

Instrumentation stayed green:

- `RealtimePerfInstrumentationTest`
- `CpuCompatLaneSmokeTest`

Those tests prove:

- partial still appears before final
- first-partial metrics are published
- Phase 2 resume path still activates
- no full-decode fallback was introduced by Phase 3

## Conclusion

Phase 3 is successful.

It delivered:

- substantially faster first visible partial
- much lower decoder session volume
- better overall final latency
- clean coexistence with Phase 2 checkpoint-resume behavior

The next bottlenecks are now better isolated:

- ingest/decode scheduling and backlog behavior
- punctuation/final-path cost
- DSP/allocation churn

That means the next phase should stop focusing on tail decode and instead move to pipeline decoupling and/or final-path cost reduction.
