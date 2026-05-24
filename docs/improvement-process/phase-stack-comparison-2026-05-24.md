# Phase Stack Comparison: Current Metric Schema Baselines

Date: `2026-05-24`
Target: Android emulator `emulator-5554`
Sample flow: tap `TEST SAMPLE` on the default `zipformer/fp32` + `vpcd balanced` configuration.

## Why This Rerun Exists

Earlier `phase2-only` and `phase2+phase3` reports were captured before the current benchmark schema existed.

By `2026-05-24`, the benchmark suite had gained additional fields such as:

- `rawFinalVisibleMs`
- `rawFinalTotalMs`
- `punctuationStartedMs`
- `punctuationPromotionMs`
- `punctuatedFinalVisibleMs`
- `finalPromotionChangedTextCount`
- `finalPromotionNoopCount`

To make the next-phase decisions on one consistent metric schema, both older stacks were rerun on the current codebase.

## Profiles Compared

All three profiles below were measured with the same current benchmark harness and summary format.

| Profile | Phase 1 | Phase 2 | Phase 3 | Phase 4 | Phase 5 | Phase 6 | Source of truth |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `phase2-only` | off | on | off | off | off | off | [phase2-only full-metrics summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260524-phase2-only-full-metrics-115604/summary.md) |
| `phase2-phase3` | off | on | on | off | off | off | [phase2-phase3 full-metrics summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260524-phase2-phase3-full-metrics-120124/summary.md) |
| `phase6` | off | on | on | off | off | on | [phase6 summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260524-phase6-final-path-110419/summary.md) |

## Important Interpretation Rule

For stacks with `Phase 6` disabled:

- `rawFinalVisibleMs`
- `rawFinalTotalMs`
- `punctuationStartedMs`
- `punctuationPromotionMs`
- `punctuatedFinalVisibleMs`
- `finalPromotionChangedTextCount`
- `finalPromotionNoopCount`

will appear in the schema, but the timing fields remain `-1` and the counts remain `0`.

That is expected. It means:

- the metric suite is now the same across all profiles
- but the two-stage final-path contract is only active when `Phase 6` is enabled

## User-Visible Contract Snapshot

### `phase2-only`

- one-stage final contract
- `tv_realtime` fills during decode
- `tv_final` only appears after punctuation has finished

### `phase2-phase3`

- still one-stage final contract
- better partial responsiveness than `phase2-only`
- `tv_final` still waits for punctuation to finish

### `phase6`

- two-stage final contract
- `tv_realtime` shows live partial text
- a raw final becomes available internally around `6.16s` median
- promoted punctuated final appears much later around `43.57s` median

Representative user-flow artifacts for `Phase 6`:

- [ui-mid.xml](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-mid.xml)
- [ui-final.xml](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260524-phase6-final-path-110419/run-01/ui-final.xml)
- [phase6 report](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/improvement-process/phase6-2026-05-24-final-path-and-punctuation-promotion.md)

## Apples-to-Apples Metric Comparison

### Core latency and decode metrics

| Metric | `phase2-only` | `phase2-phase3` | `phase6` |
| --- | ---: | ---: | ---: |
| `ttfpMs` median | 476 | 192 | 271 |
| `finalMs` median | 47617 | 44272 | 43572 |
| `stoppedMs` median | 47617 | 44272 | 43573 |
| `firstPartialTotalMs` median | 271 | 107 | 139 |
| `partialTotalMsP95` median | 633 | 358 | 362 |
| `meaningfulPartialCount` median | 13 | 13 | 13 |
| `cumulativeDecodeSteps` median | 860 | 860 | 860 |
| `decoderSessionRuns` median | 4288 | 1720 | 1720 |
| `joinerSessionRuns` median | 4288 | 2132 | 2132 |
| `partialResumeCount` median | 13 | 13 | 13 |
| `partialFullDecodeFallbackCount` median | 0 | 0 | 0 |

### Final-path and punctuation metrics

| Metric | `phase2-only` | `phase2-phase3` | `phase6` |
| --- | ---: | ---: | ---: |
| `rawFinalVisibleMs` median | -1 | -1 | 6164 |
| `rawFinalTotalMs` median | -1 | -1 | 2777 |
| `punctuationStartedMs` median | -1 | -1 | 6173 |
| `punctuationPromotionMs` median | -1 | -1 | 37399 |
| `punctuatedFinalVisibleMs` median | -1 | -1 | 43572 |
| `finalPromotionChangedTextCount` median | 0 | 0 | 1 |
| `finalPromotionNoopCount` median | 0 | 0 | 0 |
| `postProcessMsTotal` median | 36796 | 37426 | 37399 |
| `finalTotalMs` median | 39397 | 40286 | 40160 |

### DSP / buffering observability

| Metric | `phase2-only` | `phase2-phase3` | `phase6` |
| --- | ---: | ---: | ---: |
| `audioChunkCopyMsTotal` median | 0.97 | 1.04 | 0.99 |
| `featureExtractMsTotal` median | 255.74 | 240.93 | 258.63 |
| `featureExtractCallCount` median | 86 | 86 | 86 |
| `avgFeatureExtractMsPerCall` median | 2.97 | 2.80 | 3.01 |
| `decodeLoopMsTotal` median | 6629 | 3358 | 3096 |
| `encoderRunMsTotal` median | 2715 | 2892 | 2746 |

## Relative Readout

### `phase2-phase3` vs `phase2-only`

| Metric | Delta |
| --- | ---: |
| `ttfpMs` | `-59.66%` |
| `finalMs` | `-7.02%` |
| `firstPartialTotalMs` | `-60.52%` |
| `partialTotalMsP95` | `-43.44%` |
| `decoderSessionRuns` | `-59.89%` |
| `joinerSessionRuns` | `-50.28%` |
| `decodeLoopMsTotal` | `-49.34%` |

Interpretation:

- `Phase 3` is still a very strong win over `phase2-only`.
- The biggest gains remain in first visible response and decoder-session volume.
- On the current schema rerun, `Phase 3` still wins clearly even though the absolute times are slower than the historical `2026-05-23` run.

### `phase6` vs `phase2-phase3`

| Metric | Delta |
| --- | ---: |
| `ttfpMs` | `+41.15%` |
| `finalMs` | `-1.58%` |
| `firstPartialTotalMs` | `+29.91%` |
| `partialTotalMsP95` | `+1.12%` |
| `decoderSessionRuns` | `0%` |
| `joinerSessionRuns` | `0%` |
| `postProcessMsTotal` | `-0.07%` |
| `finalTotalMs` | `-0.31%` |

Interpretation:

- `Phase 6` does **not** make VPCD materially slower than `phase2-phase3`.
- The punctuation cost is effectively the same:
  - `phase2-phase3 postProcessMsTotal = 37426`
  - `phase6 punctuationPromotionMs = 37399`
- This means the large cost is inherent to the current punctuation path itself, not introduced by `Phase 6`.
- The main regressions introduced by `Phase 6` on emulator are:
  - worse `ttfpMs`
  - worse `firstPartialTotalMs`
  - a more expensive final-path contract around the same punctuation cost

### `phase6` vs `phase2-only`

| Metric | Delta |
| --- | ---: |
| `ttfpMs` | `-43.07%` |
| `finalMs` | `-8.49%` |
| `firstPartialTotalMs` | `-48.71%` |
| `decoderSessionRuns` | `-59.89%` |
| `joinerSessionRuns` | `-50.28%` |
| `postProcessMsTotal` | `+1.64%` |

Interpretation:

- Even with the `Phase 6` regressions against `phase2-phase3`, the decode-side wins from `Phase 3` are still preserved.
- That is why `phase6` remains much better than `phase2-only` in decode responsiveness, but still not better than the simpler `phase2-phase3` stack overall.

## What This Rerun Clarified

### 1. The new metrics are now applied consistently

Both older stacks now have the full current schema in their benchmark outputs.

That means future comparisons can use:

- the same field names
- the same summary script
- the same benchmark harness

without mixing historical schemas.

### 2. VPCD is the same bottleneck across `phase2-phase3` and `phase6`

This rerun resolved the earlier ambiguity.

The key numbers are:

- `phase2-phase3 postProcessMsTotal median = 37426`
- `phase6 punctuationPromotionMs median = 37399`

These are effectively the same.

So the correct conclusion is:

- `Phase 6` did **not** make VPCD meaningfully slower
- the punctuation model path is simply very expensive in both stacks
- `Phase 6` mostly changed **when** and **how** final-path work is exposed, not the underlying punctuation cost

### 3. The best pure baseline before the next phase is still `phase2-phase3`

From the current-schema reruns:

- `phase2-phase3` is still the cleanest baseline to beat
- `phase2-only` is clearly behind it
- `phase6` adds useful observability and a better split of final-path stages, but it does not beat `phase2-phase3` on overall UX yet

## Recommended Baseline Going Into The Next Phase

For performance evaluation before the next phase:

1. Treat `phase2-phase3` as the primary latency baseline.
2. Keep `phase6` as the best observability / final-path diagnosis reference.
3. Use `phase2-only` only as a lower baseline for measuring Phase 3 wins.

That gives a clean decision frame:

- if the next phase targets partial UX, compare against `phase2-phase3`
- if the next phase targets punctuation/final-path cost, compare against both `phase2-phase3` and `phase6`
