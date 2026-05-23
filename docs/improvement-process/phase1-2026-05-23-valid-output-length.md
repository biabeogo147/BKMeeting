# Phase 1 Valid Output Length Improvement Report

## Scope

Phase 1 targeted one narrow hypothesis:

- the decoder might be consuming padded encoder tail frames because it ignored the runtime encoder output-length tensor

Implemented scope:

- strengthened encoder output classification in `OnnxModelInspector`
- consumed runtime `encoder_out_lens` in `BeamSearchTransducerDecoder`
- extended benchmark summary metrics with:
  - `cumulativeValidEncoderSteps`
  - `avgValidStepsPerMeaningfulPartial`
  - `avgDecodeStepsPerMeaningfulPartial`

Out-of-scope:

- beam-size changes
- partial policy changes
- punctuation changes
- incremental decode changes

## Commands Run

```powershell
.\gradlew.bat clean :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --tests "com.navis.bkacs.asr.model.OnnxModelInspectorTest" --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1 -RunRoot .\artifacts\perf\20260523-phase0-baseline-112414
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
adb -s emulator-5554 install -r app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk
adb -s emulator-5554 install -r app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase1-valid-output-length
```

## Evidence

- Phase 0 baseline:
  - `artifacts/perf/20260523-phase0-baseline-112414/summary.md`
- Phase 1 benchmark:
  - `artifacts/perf/20260523-phase1-valid-output-length-123527/summary.md`

## Before / After

| Metric | Phase 0 Median | Phase 1 Median | Delta | Delta % | Gate |
| --- | ---: | ---: | ---: | ---: | --- |
| `ttfpMs` | 141 | 149 | +8 | +5.67% | Pass (`<= +10%`) |
| `finalMs` | 49734 | 50557 | +823 | +1.65% | Pass (`<= +5%`) |
| `meaningfulPartialCount` | 14 | 14 | 0 | 0.00% | Neutral |
| `cumulativeValidEncoderSteps` | 2515 | 2515 | 0 | 0.00% | Fail (expected decrease) |
| `cumulativeDecodeSteps` | 2515 | 2515 | 0 | 0.00% | Fail (expected decrease) |
| `avgValidStepsPerMeaningfulPartial` | 179.64 | 179.64 | 0.00 | 0.00% | Fail (expected decrease) |
| `avgDecodeStepsPerMeaningfulPartial` | 179.64 | 179.64 | 0.00 | 0.00% | Fail (expected decrease) |
| `decoderSessionRuns` | 12511 | 12511 | 0 | 0.00% | Neutral |

## Acceptance Outcome

Phase 1 success gate from the plan:

- runtime valid-length consumption is covered by unit tests: **pass**
- benchmark harness remains green: **pass**
- `cumulativeDecodeSteps` median decreases vs Phase 0: **fail**
- `avgDecodeStepsPerMeaningfulPartial` median decreases vs Phase 0: **fail**
- `ttfpMs` median does not regress by more than `10%`: **pass**
- `finalMs` median does not regress by more than `5%`: **pass**

## Conclusion

**Result: `inconclusive`**

The code change is real and protected by unit tests, but the current emulator benchmark did **not** show any reduction in decode-step volume or valid-step volume on the sample fixture.

That means the Phase 1 hypothesis was **not proven** on this artifact set. The most likely explanations are:

- the encoder output tensor shape already reflects the runtime valid length, so the extra length tensor does not reduce work on this model/export
- or the current sample path never produces a mismatch between padded output capacity and actual runtime output length

## What We Gained Anyway

Even though the benchmark did not improve, the codebase is now more robust:

- if a future model/export returns a padded encoder output tensor plus a shorter runtime length tensor, the decoder will now respect the shorter length
- the benchmark protocol can now distinguish step-count metrics more clearly for later phases

## Next Recommendation

Do not spend more time trying to squeeze wins from this exact Phase 1 hypothesis on emulator.

Move to the next higher-probability source of waste:

- `Phase 2`: make `decodePartial()` truly incremental

That phase is much more likely to reduce:

- `cumulativeDecodeSteps`
- `decoderSessionRuns`
- `finalMs`
- user-visible partial update cost
