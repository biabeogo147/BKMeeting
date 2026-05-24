# Phase Stack Comparison: `phase2-only` vs `phase2-phase3` vs `phase2-3-5`

Date: `2026-05-24`
Target: Android emulator `emulator-5554`
Sample flow: tap `TEST SAMPLE` on the default `zipformer/fp32` + `vpcd balanced` configuration.

## Scope

This note compares three runtime stacks that all keep `Phase 1` and `Phase 4` disabled:

| Profile | Phase 1 | Phase 2 | Phase 3 | Phase 4 | Phase 5 | Source of truth |
| --- | --- | --- | --- | --- | --- | --- |
| `phase2-only` | off | on | off | off | off | [phase2 benchmark summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260523-phase2-incremental-partial-decode-150337/summary.md) |
| `phase2-phase3` | off | on | on | off | off | [phase3 benchmark summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260523-phase3-first-partial-policy-193548/summary.md) |
| `phase2-3-5` | off | on | on | off | on | [phase5 benchmark summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260523-phase5-dsp-buffering-233708/summary.md) |

## User-Visible Output

### Canonical final text

The canonical punctuated final result captured on emulator user-flow runs is:

`Chào các bạn, hôm nay chúng ta cùng nhau đến với bài học Deep Learning phần số 13 đáng lý, bài này đã học từ ngày 21/12/2020, năm nhưng vì nghỉ Tết chúng ta dời lịch đến ngày 22/2/2026.`

### Output behavior by profile

| Profile | Mid-run UI | End-state UI | Final text evidence |
| --- | --- | --- | --- |
| `phase2-only` | `tv_state=RUNNING`, `tv_realtime` fills with raw partial transcript | `tv_state=STOPPED`, `tv_last_error` empty, `tv_final` populated | exact text captured in [phase2 ui-final.xml](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/android-ui/20260523-phase2-user-flow/ui-final.xml) |
| `phase2-phase3` | instrumentation proves partial appears before final and smoke flow stays green | instrumentation proves final state is reached without regression | no dedicated retained `ui-final.xml` snapshot was archived for this profile; functional proof comes from [phase3 report](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md) |
| `phase2-3-5` | `tv_state=RUNNING`, `tv_realtime` shows raw uppercase partial text | `tv_state=STOPPED`, `tv_last_error` empty, `tv_final` populated | exact text captured in [phase235 ui-final.xml](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/android-ui/20260524-phase235-config-check/ui-final.xml) |

## Benchmark Comparison

The table below is the fairest apples-to-apples comparison because each row comes from the stored benchmark summary for that phase stack, using the same 3-run harness.

| Metric | `phase2-only` | `phase2-phase3` | `phase2-3-5` |
| --- | ---: | ---: | ---: |
| `ttfpMs` median | 152 | 78 | 159 |
| `finalMs` median | 40343 | 33541 | 39657 |
| `meaningfulPartialCount` median | 14 | 14 | 13 |
| `cumulativeDecodeSteps` median | 867 | 867 | 860 |
| `decoderSessionRuns` median | 4319 | 1727 | 1720 |
| `joinerSessionRuns` median | 4319 | 2139 | 2132 |
| `partialResumeCount` median | 14 | 14 | 13 |
| `partialFullDecodeFallbackCount` median | 0 | 0 | 0 |
| `postProcessMsTotal` median | 32553 | 29340 | 33989 |
| `finalTotalMs` median | 34784 | 31094 | 36572 |

### Extra metrics that only become available after later phases

| Metric | `phase2-only` | `phase2-phase3` | `phase2-3-5` |
| --- | ---: | ---: | ---: |
| `firstPartialTotalMs` median | n/a | 27 | 72 |
| `partialTotalMsP95` median | n/a | 260 | 332 |
| `audioChunkCopyMsTotal` median | n/a | n/a | 2.27 |
| `featureExtractMsTotal` median | n/a | n/a | 224.21 |
| `featureExtractCallCount` median | n/a | n/a | 86 |
| `avgFeatureExtractMsPerCall` median | n/a | n/a | 2.61 |
| `decodeLoopMsTotal` median | n/a | n/a | 2839 |

## Relative Readout

### `phase2-phase3` vs `phase2-only`

| Metric | Delta |
| --- | ---: |
| `ttfpMs` | `-48.68%` |
| `finalMs` | `-16.86%` |
| `decoderSessionRuns` | `-60.01%` |
| `joinerSessionRuns` | `-50.47%` |
| `postProcessMsTotal` | `-9.87%` |
| `finalTotalMs` | `-10.61%` |

Interpretation:

- `phase2-phase3` is the strongest overall emulator profile among the three for first visible response and whole-sample completion.
- The main win of `Phase 3` is not fewer decode timesteps; it is much cheaper decoder/joiner work per partial.

### `phase2-3-5` vs `phase2-phase3`

| Metric | Delta |
| --- | ---: |
| `ttfpMs` | `+103.85%` |
| `finalMs` | `+18.23%` |
| `meaningfulPartialCount` | `-7.14%` |
| `decoderSessionRuns` | `-0.41%` |
| `joinerSessionRuns` | `-0.33%` |
| `postProcessMsTotal` | `+15.84%` |
| `finalTotalMs` | `+17.62%` |

Interpretation:

- `Phase 5` keeps the major `Phase 2` and `Phase 3` decode-structure wins.
- But on the current emulator benchmark, `phase2-3-5` is slower than `phase2-phase3` for first partial and final completion.
- The value of `Phase 5` today is mostly in DSP/buffer cleanup and better observability, not yet in headline latency.

### `phase2-3-5` vs `phase2-only`

| Metric | Delta |
| --- | ---: |
| `ttfpMs` | `+4.61%` |
| `finalMs` | `-1.70%` |
| `decoderSessionRuns` | `-60.18%` |
| `joinerSessionRuns` | `-50.64%` |
| `finalTotalMs` | `+5.14%` |

Interpretation:

- Even with the `Phase 5` regression relative to `phase2-phase3`, the stack still preserves most of the heavy decoder-session reduction first introduced by `Phase 3`.
- The mixed result suggests the next optimization phase should target final-path cost and post-process cost rather than DSP allocation alone.

## Exact User-Flow Validation For `phase2-3-5`

The benchmark table above uses the stored 3-run median from the `Phase 5` benchmark. Separately, the current default config on `2026-05-24` was tested again like a normal user by launching the app, tapping `TEST SAMPLE`, and capturing the UI and `logcat`.

Artifacts:

- [phase235 ui-mid.xml](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/android-ui/20260524-phase235-config-check/ui-mid.xml)
- [phase235 ui-final.xml](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/android-ui/20260524-phase235-config-check/ui-final.xml)
- [phase235 logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/android-ui/20260524-phase235-config-check/logcat.txt)

Observed from that exact run:

| Observation | Value |
| --- | --- |
| mid-run state | `RUNNING` |
| partial text visible | yes |
| end state | `STOPPED` |
| last error | empty |
| final text | canonical punctuated text shown above |
| first partial offset | about `250ms` after run start |
| `firstPartialTotalMs` | `85` |
| `meaningfulPartialCount` | `13` |
| `cumulativeDecodeSteps` | `860` |
| `decoderSessionRuns` | `1720` |
| `postProcessMsTotal` | `33076` |
| `finalTotalMs` | `35768` |
| whole-run wall clock | about `38954ms` |

## Bottom Line

If the question is “which stack gives the best output today on emulator,” the answer is:

1. `phase2-phase3` is the best current latency profile.
2. `phase2-3-5` is functionally correct and keeps the shared-path structural wins, but it is not yet the best performer.
3. `phase2-only` is already much better than pre-Phase-2 baseline, but it is clearly behind `phase2-phase3` on first visible response.

That means the current default stack `phase2-3-5` is acceptable for correctness and observability, but the best pure performance reference to beat in later phases is still `phase2-phase3`.
