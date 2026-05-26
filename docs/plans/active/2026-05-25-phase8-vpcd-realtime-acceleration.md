# Phase 8 VPCD Realtime Acceleration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn punctuation from the dominant latency bottleneck into a bounded stage that feels realtime enough for app use, while preserving output quality through strict golden-sample gates and keeping the winner lane compatible with the official Android QNN app path.

**Architecture:** `Phase 8` is a VPCD-first phase with three tracks. Track A adds punctuation-only observability so artifact changes can be measured honestly instead of hidden inside full ASR flow timing. Track B explores smaller and cheaper VPCD artifact lanes by shrinking fixed shapes and decode budgets while retaining the surviving `VPCD-L2-decoder-expanded` quantization policy as the default recipe family. Track C adds app/runtime lanes that reduce how much text the model must process at once through chunking and fast-path promotion, but only after artifact-only lanes have been measured cleanly. Promotion remains fail-closed: a lane is only allowed to advance if it stays exact or near-exact on the golden sample set with zero critical regressions.

**Tech Stack:** Android Java, ONNX Runtime Android, Qualcomm AI Hub / Workbench, local AIMET VPCD quantization flow, PowerShell benchmark tooling, Android instrumentation, ADB QA, deferred Snapdragon validation after emulator/host shortlist selection.

---

## Why Phase 8 Exists

Fresh cloud-device evidence shows the app no longer fails to load or run the winner lanes:

- `ZIP-L2-decoder-joiner-qnn` runs end-to-end on the official Android QNN lane
- `VPCD-L2-decoder-expanded` runs end-to-end on the official Android QNN lane
- the user-visible problem is now almost entirely punctuation cost

Reference evidence:

- [phase7 lane matrix](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/qnn/phase7-lane-matrix.md)
- [phase7 report](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md)
- [cloud-device user flow log](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/official-device-validation/20260525-phase7-device/user-flow-logcat.txt)

Current bottleneck numbers from the cloud device user-like run:

- `rawFinalVisibleMs ~= 11829`
- `punctuationPromotionMs ~= 170859`
- `finalTotalMs ~= 177885`

Current emulator-side evidence says the same bottleneck exists even before the device:

- `phase2-phase3 postProcessMsTotal median = 37426`
- `phase6 punctuationPromotionMs median = 37399`

That means:

1. the major remaining problem is not ASR bring-up
2. the major remaining problem is not `Phase 6` event sequencing
3. the major remaining problem is the cost and shape of the VPCD lane itself

## Scope Lock

Phase 8 may change:

- VPCD artifact shapes and decode budget
- VPCD quantization lane selection within the surviving quality envelope
- punctuation input segmentation and promotion strategy
- punctuation-only observability and benchmark tooling

Phase 8 must not:

- change Zipformer winner lane selection unless a VPCD-facing change forces it
- regress the official Android QNN packaging path
- silently weaken golden-sample quality gates just to get a faster model
- claim Snapdragon/NPU speedup based on emulator-only evidence

## Hard Quality Rule

`Faster` is never enough on its own.

A Phase 8 VPCD lane only survives if it is:

- `GREEN`: exact enough to be a promotion candidate
- or `YELLOW`: near-golden with zero critical regressions and explicitly marked as a diagnostic challenger

Anything else is `RED` and must be rejected.

### GREEN gate

A lane is `GREEN` only if all are true:

1. canonical sample output matches expected output exactly after whitespace normalization
2. overall exact-match rate across `golden_samples.jsonl` is at least `95%`
3. normalized CER is at most `1.0%`
4. critical regression count is `0`

### YELLOW gate

A lane is `YELLOW` only if all are true:

1. canonical sample output still matches expected output exactly after whitespace normalization
2. overall exact-match rate across `golden_samples.jsonl` is at least `85%`
3. normalized CER is at most `2.0%`
4. critical regression count is `0`

`YELLOW` lanes may be benchmarked for learning, but they do not become the shipping winner without explicit human approval.

### RED gate

A lane is `RED` if any are true:

- canonical sample no longer matches
- exact-match rate is below `85%`
- normalized CER is above `2.0%`
- any critical regression appears in dates, numbers, names, or sentence-final punctuation

## Baseline To Beat

Use these two baselines simultaneously:

### App baseline

- `Phase 2 + Phase 3 + Phase 6`
- winner lanes:
  - `ZIP-L2-decoder-joiner-qnn`
  - `VPCD-L2-decoder-expanded`

### Punctuation-only baseline

- current `precompiled_qnn_onnx` VPCD bundle:
  - `fixed_input_shapes = 1024 x 128`
  - `quantization preset = sd8g2_balanced`

The current Android-ready winner bundle is also very large:

- `model.bin ~= 566.76 MiB`
- full Android-ready bundle ~= `577.29 MiB`

Phase 8 should reduce latency first, but any lane that also reduces package size gets priority among otherwise-equal candidates.

## What Phase 8 Will Try

Phase 8 intentionally explores multiple VPCD lanes in a specific order.

### Track A: Punctuation-only observability lanes

These lanes do not change the model. They exist to give us honest attribution.

- `VPCD-O0-control`
  - current winner bundle
  - punctuation-only benchmark on host and Android

### Track B: Artifact shrink lanes

These lanes keep the `VPCD-L2-decoder-expanded` recipe family when possible, but shrink fixed shapes and decode budget aggressively.

- `VPCD-A0-control-1024x128-L2`
  - exact current winner
- `VPCD-A1-512x64-L2`
  - first serious candidate
  - halve source shape and halve decode budget
- `VPCD-A2-384x64-L2`
  - push source shape lower while keeping decoder budget moderate
- `VPCD-A3-256x48-L2`
  - strongest likely realtime-oriented artifact candidate
- `VPCD-A4-384x64-L1`
  - fallback lane if `L2`-family quality drifts under smaller shapes

### Track C: Runtime shrink lanes

These lanes keep the winning artifact family, but change how much text is sent into punctuation at once.

- `VPCD-R0-full-transcript`
  - control path
- `VPCD-R1-tail-window`
  - punctuate only the latest tail window for fast promotion
  - then optionally keep a slower refinement path
- `VPCD-R2-overlap-chunking`
  - split raw final text into chunks with token overlap
  - punctuate chunk-by-chunk
  - stitch outputs deterministically
- `VPCD-R3-fast-promote-then-refine`
  - publish a fast punctuation candidate from a bounded window
  - run a slower full refinement only if it can materially improve text

Track C exists because even a better artifact may still be too slow if we insist on reprocessing a long full transcript every time.

## Phase 8 Winner Rule

The winner is chosen in layers:

1. any `RED` lane is removed immediately
2. among `GREEN` lanes, prefer the one with the lowest punctuation latency
3. if two `GREEN` lanes are close, prefer the smaller package
4. if no `GREEN` lane is fast enough, evaluate `YELLOW` lanes only as explicit trade-off candidates
5. no runtime lane can win unless its artifact lane already survived host-side quality gates

## Success Targets

Phase 8 is only considered successful if it produces a clearly better VPCD shortlist.

### Emulator / host targets

- punctuation-only median latency drops by at least `50%` vs `VPCD-O0-control`
- app-level `punctuationPromotionMs` median drops by at least `50%` vs current `Phase 6`
- no critical regressions in the golden set
- at least one surviving `GREEN` candidate exists

### Device-readiness targets

Before the next cloud-device session, Phase 8 must leave behind:

- one primary VPCD candidate
- one safer fallback candidate
- benchmark artifacts proving why both were selected

## Current Execution Decision (2026-05-25)

Phase 8 is no longer exploring all artifact lanes evenly.

Local evidence now freezes the work into a narrower strategy:

- `primary local artifact lane`: `VPCD-A4-384x64-L1`
- `diagnostic challenger`: `VPCD-A1-512x64-L2`
- `parked lanes`: `VPCD-A2-384x64-L2`, `VPCD-A3-256x48-L2`

Why this decision is locked in:

1. `A4` is `GREEN` on the host golden gate and keeps host punctuation-only latency close to control while using the smaller `384 x 64` shape.
2. `A1` is also `GREEN`, but its host latency regressed badly, so it is not the default promotion candidate.
3. `A2` and `A3` both fail earlier than quality evaluation because retained AIMET export is unstable for them locally; spending more local time on those lanes is currently lower value than testing runtime shrink strategies on the surviving lanes.

This means the next local work before any cloud NPU session is:

1. use `A4` as the control artifact for runtime shrink experiments
2. keep `A1` available only as a challenger if `A4` cannot produce enough app-level improvement
3. do not reopen `A2/A3` until there is a dedicated export-stability task
4. only after a runtime winner exists should we rebuild heavy artifacts, materialize Android-ready bundles, and prepare the exact commands for the cloud session

## Pre-NPU Readiness Rule

Do not open a cloud device just to continue exploring.

The next NPU session is only justified when all of the following are true:

1. one runtime strategy on top of `A4` has been selected as the local winner
2. one fallback path has been frozen (`A4` baseline or `A1` challenger)
3. full emulator user-like flow has been rerun with the winning runtime strategy
4. the Android-ready bundle that will be pushed to the device has been rebuilt and staged locally
5. the exact install / strict-test / smoke / logcat commands have been written down in the report so the cloud session is execution-only rather than exploratory

## File Map

### Planning and reporting

- Create: `docs/plans/active/2026-05-25-phase8-vpcd-realtime-acceleration.md`
- Modify: `docs/plans/active/2026-05-23-android-realtime-performance-roadmap.md`
- Create: `docs/qnn/phase8-vpcd-lane-matrix.md`
- Create: `docs/improvement-process/phase8-<date>-vpcd-realtime-acceleration.md`

### Python / artifact generation

- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/On_device_Ai_option1_pilots.ipynb`
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/src/quantize/projects/vpcd.py`
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/src/aihub/phase7.py`
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/src/aihub/session.py`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_vpcd_latency.py`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/build_phase8_vpcd_candidate.py`

### Android runtime / app integration

- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`

### Android tests / benchmark tooling

- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdPerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/QnnOfficialPrecompiledLaneSmokeTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `tools/perf/run-android-realtime-benchmark.ps1`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`

---

## Task 0: Freeze A VPCD-Only Baseline

**Purpose:** Stop benchmarking punctuation indirectly through ASR-only numbers.

**Files:**
- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdPerfInstrumentationTest.java`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_vpcd_latency.py`
- Create after completion: `docs/improvement-process/phase8-<date>-vpcd-realtime-acceleration.md`

- [ ] **Step 1: Add a punctuation-only Android instrumentation harness**

Run the current winning VPCD bundle directly on a fixed transcript input set and emit:

- `vpcdSessionInitMs`
- `vpcdProcessMs`
- `vpcdTokenCount`
- `vpcdInputCharCount`
- `vpcdOutputChanged`

- [ ] **Step 2: Add a host-side punctuation-only latency harness**

Run the same golden set against the CPU-loadable source bundles and capture:

- per-sample latency
- median latency
- p95 latency
- exact-match rate
- normalized CER

- [ ] **Step 3: Capture and record the control baseline**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\python-model-test
python scripts/eval_vpcd_golden.py --bundle-root build/model_bundle/vpcd/qnn_fixed_1024x128 --label phase8-vpcd-control
python scripts/eval_vpcd_latency.py --bundle-root build/model_bundle/vpcd/qnn_fixed_1024x128 --label phase8-vpcd-control

cd D:\DS-AI\BKMeeting-Research\BKMeeting
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.postprocess.runtime.VpcdPerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

**Task 0 success gate:**

- we have a punctuation-only latency baseline outside the full ASR flow
- Android and host harnesses emit comparable candidate labels

---

## Task 1: Build The Shape-Shrink Candidate Matrix

**Purpose:** Attack the biggest likely multiplier first: the current `1024 x 128` fixed-shape artifact budget.

**Files:**
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/src/quantize/projects/vpcd.py`
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/src/aihub/session.py`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/build_phase8_vpcd_candidate.py`
- Create: `docs/qnn/phase8-vpcd-lane-matrix.md`

- [ ] **Step 1: Make fixed shapes and decode budget explicit inputs**

The tooling must be able to generate at least:

- `1024x128`
- `512x64`
- `384x64`
- `256x48`

- [ ] **Step 2: Freeze the lane matrix with exact labels**

Lock these first-pass labels:

- `VPCD-A0-control-1024x128-L2`
- `VPCD-A1-512x64-L2`
- `VPCD-A2-384x64-L2`
- `VPCD-A3-256x48-L2`
- `VPCD-A4-384x64-L1`

- [ ] **Step 3: Generate each candidate bundle locally**

Each generated lane must leave behind:

- source bundle root
- frozen input-shape metadata
- quantization policy summary
- size report

**Task 1 success gate:**

- every planned candidate can be built reproducibly
- each lane has a stable label and metadata record

---

## Task 2: Run Golden Quality Gates Before Any App Benchmark

**Purpose:** Reject bad lanes early and cheaply.

**Files:**
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_vpcd_golden.py`
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/src/aihub/phase7.py`
- Create or modify: `docs/qnn/phase8-vpcd-lane-matrix.md`

- [ ] **Step 1: Evaluate every candidate lane against the golden set**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\python-model-test
python scripts/eval_vpcd_golden.py --bundle-root <candidate-root> --label <candidate-label>
```

- [ ] **Step 2: Classify each lane as GREEN, YELLOW, or RED**

Record exact:

- `exact_match_rate`
- `normalized_cer`
- `critical_regression_count`
- canonical-sample match result

- [ ] **Step 3: Remove all RED lanes from the rest of the phase**

Do not benchmark them on Android. Do not push them toward AI Hub compile.

**Task 2 success gate:**

- at least one `GREEN` lane survives
- every removed lane has a written rejection reason

---

## Task 3: Benchmark Surviving Artifact Lanes In Isolation

**Purpose:** Find out whether shape shrink alone gives a real latency win before changing runtime behavior.

**Files:**
- Modify: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdPerfInstrumentationTest.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `docs/improvement-process/phase8-<date>-vpcd-realtime-acceleration.md`

- [ ] **Step 1: Run punctuation-only Android benchmarks for surviving lanes**

Measure:

- session init
- median process time
- p95 process time
- output changed ratio

- [ ] **Step 2: Compare against control lane**

The first promotion target is simple:

- `median vpcdProcessMs` improves by at least `35%`
- `p95 vpcdProcessMs` improves by at least `35%`
- lane remains `GREEN`

- [ ] **Step 3: Pick the best pure-artifact shortlist**

Keep:

- one primary candidate
- one fallback candidate

**Task 3 success gate:**

- we know whether shape shrink alone is enough
- we have a primary and fallback artifact lane for runtime experiments

**Current outcome after local execution:**

- `A4` is the primary local artifact lane
- `A1` is the challenger lane
- `A2/A3` are paused due to retained AIMET export instability

This makes Task 3 complete enough for the current branch of the plan. The remainder of Phase 8 should move to runtime shrink experiments instead of continuing blind artifact exploration.

---

## Task 4: Add Runtime Shrink Lanes On Top Of A4

**Purpose:** Reduce punctuation cost further by reducing the amount of transcript processed in one pass, using `A4` as the local artifact control.

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`

- [ ] **Step 1: Freeze explicit runtime strategy config**

At minimum support:

- `FULL_TRANSCRIPT`
- `TAIL_WINDOW`
- `OVERLAP_CHUNKS`
- `FAST_PROMOTE_THEN_REFINE`

- [ ] **Step 2: Implement deterministic chunking and stitching**

Chunking must be reproducible and testable. It must never reorder text or duplicate overlapping spans in the merged output.

- [ ] **Step 3: Benchmark runtime lanes on `A4` first**

Promote only if:

- quality stays `GREEN`, or at worst `YELLOW` with zero critical regressions
- app-level `punctuationPromotionMs` improves by at least `40%` vs artifact-only control

- [ ] **Step 4: Only test `A1` if `A4` runtime lanes fail the app-level gate**

`A1` is not the default artifact winner. Use it only to answer a specific question:

- can a slower host-side challenger still outperform `A4` once the real Android/QNN path and runtime shrink strategy are applied?

If `A4` already wins locally at the app level, skip `A1` and preserve time / disk.

**Task 4 success gate:**

- at least one runtime shrink lane beats the pure-artifact control meaningfully
- chunk merge correctness is test-protected

**Current Task 4 local scouting status (2026-05-25):**

- explicit runtime strategy config and deterministic segmentation/stitching are now implemented locally
- `VPCD-R1-tail-window` with `tail = 12` is the current Android punctuation-only latency frontrunner on the control bundle
- a temporary app-level smoke replay on the emulator showed `VPCD-R1-tail12` collapsing `punctuationPromotionMs` from `23035` to `1625`
- that lane is still `YELLOW`, not `GREEN`, because canonical exact match is lost
- `VPCD-R2-overlap-chunking` is currently unstable on the emulator and should not advance without a focused debugging pass
- default config must remain on the safe baseline until either:
  - a `GREEN` runtime lane exists
  - or a human explicitly accepts a `YELLOW` diagnostic lane for cloud validation

---

## Task 5: Run Full App Benchmarks On The Runtime Winner

**Purpose:** Bring punctuation-only wins back into the real app path on emulator, and decide what will actually be carried into the next NPU session.

**Files:**
- Modify: `tools/perf/run-android-realtime-benchmark.ps1`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/QnnOfficialPrecompiledLaneSmokeTest.java`
- Modify: `docs/improvement-process/phase8-<date>-vpcd-realtime-acceleration.md`

- [ ] **Step 1: Wire the current winning runtime strategy on top of `A4` into app config**

Run full emulator QA with:

- `RealtimePerfInstrumentationTest`
- `CpuCompatLaneSmokeTest`
- adb-driven user-like sample flow

- [ ] **Step 2: Compare against the current shipping winner**

Required metrics:

- `rawFinalVisibleMs`
- `punctuationPromotionMs`
- `finalMs`
- final text parity on canonical sample

- [ ] **Step 3: Re-run the fallback only if needed**

Only if the `A4` runtime winner is not convincing enough:

- rerun the same app-level benchmark stack on the `A1` challenger
- or rerun the `A4` baseline without runtime shrink as the safer fallback

Do not benchmark extra combinations unless they answer a real selection question.

**Task 5 success gate:**

- app-level `punctuationPromotionMs` drops by at least `50%` vs current `Phase 6`
- final text remains acceptable under the golden rules
- one primary + one fallback lane are ready for the next cloud-device session

### Current Task 5 checkpoint (2026-05-25)

Task 5 now has a unified app-level harness instead of a mix of temporary asset swaps and direct engine-only runs.

- `MainActivity` accepts punctuation benchmark overrides through `Intent` extras
- `AsrViewModel` reconfigures the active session from those overrides
- `CpuCompatLaneSmokeTest` now launches the real activity with the same override bundle used by `RealtimePerfInstrumentationTest`

That unified local path has already been exercised on the recovered `A4` artifact:

- `A4-R0` (`FULL_TRANSCRIPT`)
  - `RealtimePerfInstrumentationTest`
    - `rawFinalVisibleMs = 3465`
    - `punctuationPromotionMs = 87981`
    - `finalTotalMs = 89561`
  - `CpuCompatLaneSmokeTest`
    - `rawFinalVisibleMs = 2975`
    - `punctuationPromotionMs = 86969`
    - `finalTotalMs = 88169`
- `A4-R1-tail12` (`TAIL_WINDOW`, `tail = 12`)
  - `RealtimePerfInstrumentationTest`
    - `rawFinalVisibleMs = 2898`
    - `punctuationPromotionMs = 13166`
    - `finalTotalMs = 14349`
  - `CpuCompatLaneSmokeTest`
    - `rawFinalVisibleMs = 3002`
    - `punctuationPromotionMs = 13706`
    - `finalTotalMs = 14924`

Local decision from this checkpoint:

1. `A4-R1-tail12` is the current primary runtime challenger for the next NPU session.
2. `A4-R0` remains the safe runtime fallback on the same recovered artifact.
3. `A1` should stay parked unless the real QNN/device path disproves `A4-R1-tail12`.
4. `A4-R1-tail12` is still `YELLOW`, not `GREEN`, because the punctuation-only quality gate remains `1 / 2` exact matches even though the canonical sample stays exact.

---

## Task 6: Freeze The Pre-NPU Handoff

**Purpose:** Make the next cloud-device session execution-only, not exploratory.

**Files:**
- Modify: `docs/qnn/phase8-vpcd-lane-matrix.md`
- Modify: `docs/improvement-process/phase8-<date>-vpcd-realtime-acceleration.md`
- Modify if needed: `python-model-test/On_device_Ai_option1_pilots.ipynb`

- [ ] **Step 1: Rebuild the heavy artifact(s) that will actually be used**

Before the cloud session, ensure the selected primary lane and fallback lane exist again on disk in the exact form needed for:

- AI Hub compile
- Android bundle materialization
- app asset sync

- [ ] **Step 2: Materialize and stage the Android-ready bundle locally**

Leave behind:

- retained/source evidence
- compiled evidence
- Android-ready bundle directory
- exact size report

- [ ] **Step 3: Freeze the cloud-session command sheet**

Write down the exact commands for:

- install APK and test APK
- strict punctuation test
- strict ASR test
- app smoke
- user-like adb flow
- logcat capture

**Task 6 success gate:**

- the next cloud session requires no lane discovery
- all decisions are reduced to primary vs fallback confirmation
- all heavyweight local rebuild steps are already done

### Current Task 6 checkpoint (2026-05-25)

The primary lane is now materially ahead of the fallback in pre-NPU readiness.

- `VPCD-A4-384x64-L1`
  - host golden rebuilt cleanly from the true `384 x 64` manifest
  - AI Hub compile recovered:
    - compile job `jp8w9nxop`
    - target model `mnjd5v7xn`
  - live inference evidence recovered:
    - inference job `j5wmvklmg`
  - retained deployment package exists
  - Android-ready bundle exists
- `VPCD-A1-512x64-L2`
  - still only a diagnostic challenger
  - local AIMET container still exits before the final export / QDQ handoff is frozen cleanly

As of this checkpoint, the next local steps should prioritize runtime strategy selection on top of `A4` rather than further artifact-lane exploration.

The runtime side of that decision is now effectively frozen too:

- `primary runtime strategy`: `A4-R1-tail12`
- `safe runtime fallback`: `A4-R0`

That means the next cloud session should not reopen runtime-lane discovery unless:

1. `A4-R1-tail12` underperforms on real QNN/device latency
2. or its `YELLOW` quality trade-off is rejected after side-by-side device evidence

---

## Task 7: Cloud NPU Execution Playbook

**Purpose:** Turn the next Snapdragon / cloud-device session into a short confirmation run with explicit stop conditions, not another exploratory debugging session.

**Default assumptions for this task:**

- `ADB host = 127.0.0.1`
- `ADB port = 15037`
- `primary VPCD lane = VPCD-A4-384x64-L1`
- `fallback VPCD lane = VPCD-A1-512x64-L2`
- `Zipformer lane = ZIP-L2-decoder-joiner-qnn`
- `BKMeeting root = D:\DS-AI\BKMeeting-Research\BKMeeting`
- `python-model-test root = D:\DS-AI\BKMeeting-Research\python-model-test`

If any of those inputs differ at handoff time, update them in the report before opening the device session.

**Files:**
- Modify: `docs/improvement-process/phase8-<date>-vpcd-realtime-acceleration.md`
- Modify: `docs/qnn/phase8-vpcd-lane-matrix.md`
- Reuse: `tools/qnn/check-local-qnn-prereqs.ps1`
- Reuse: `tools/qnn/run-qnn-device-validation.ps1`
- Reuse: `D:/DS-AI/BKMeeting-Research/python-model-test/src/tools/sync_android_bundle.py`

- [ ] **Step 1: Confirm preflight before touching the device**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\BKMeeting
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 devices -l
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell getprop ro.product.model
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell dumpsys power | Select-String mWakefulness
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell uiautomator dump /sdcard/preflight-ui.xml
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 pull /sdcard/preflight-ui.xml .\artifacts\official-device-validation\phase8-preflight-ui.xml
```

Expected:

- `adb devices -l` shows exactly one online device
- `ro.product.model` matches the expected Snapdragon session
- `mWakefulness` is not `Dozing`
- preflight UI dump is launcher or unlocked app surface, not keyguard

Stop immediately if any are false. Do not spend the cloud session debugging tunnel or keyguard. Re-open the session only after the environment is stable.

- [ ] **Step 2: Sync the exact primary artifact set into BKMeeting**

Run the primary-lane sync first:

```powershell
cd D:\DS-AI\BKMeeting-Research\python-model-test
python -m tools.sync_android_bundle --project zipformer --variant precompiled_qnn_onnx --source-bundle D:\DS-AI\BKMeeting-Research\python-model-test\build\phase7\android-bundles\zip-l2-decoder-joiner-qnn --bkmeeting-root D:\DS-AI\BKMeeting-Research\BKMeeting --overwrite
python -m tools.sync_android_bundle --project vpcd --variant precompiled_qnn_onnx --source-bundle D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\android-bundles\vpcd-a4-384x64-l1 --bkmeeting-root D:\DS-AI\BKMeeting-Research\BKMeeting --overwrite
```

If the primary lane is not present on disk yet, rebuild it before continuing. Do not improvise with older artifacts.

- [ ] **Step 3: Rebuild the exact APK pair that will be installed**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\BKMeeting
.\gradlew.bat :app:testQnnOfficialArm64DebugUnitTest --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64Debug :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Expected outputs:

- `D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug.apk`
- `D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug-androidTest.apk`

If the unit test or either assemble step fails, stop. The cloud session should not be used to debug a broken local build.

- [ ] **Step 4: Install cleanly, with signature-mismatch recovery scripted up front**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\BKMeeting
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 install -r .\app\build\outputs\apk\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug.apk
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 install -r .\app\build\outputs\apk\androidTest\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug-androidTest.apk
```

If either install returns `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, run exactly:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 uninstall com.navis.bkacs
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 uninstall com.navis.bkacs.test
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 install -r .\app\build\outputs\apk\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug.apk
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 install -r .\app\build\outputs\apk\androidTest\qnnOfficialArm64\debug\app-qnnOfficialArm64-debug-androidTest.apk
```

Do not continue with a half-installed pair.

- [ ] **Step 5: Run strict punctuation validation before any ASR or smoke work**

Run:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell am instrument -w -r -e qnn.htp.required true -e class com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Pass rule:

- strict VPCD test returns `OK (1 test)`

Fail rule:

- if the primary VPCD lane fails strict, stop using it immediately
- pivot to the fallback VPCD lane by repeating Step 2 through Step 5 with `vpcd-a1-512x64-l2`
- if fallback also fails strict, end the session and return to local work

- [ ] **Step 6: Run strict Zipformer validation second**

Run:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell am instrument -w -r -e qnn.htp.required true -e class com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Pass rule:

- strict ASR test returns `OK (1 test)`
- diagnostics confirm `encoder=QNN_HTP`, `decoder=QNN_HTP`, `joiner=QNN_HTP`

Fail rule:

- if this fails on the already-selected Zipformer winner, stop the session and log it as environment or integration drift
- do not open new Zipformer lanes during the device session

- [ ] **Step 7: Run the official precompiled app smoke**

Run:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell am instrument -w -r -e qnn.htp.required true -e class com.navis.bkacs.runtime.QnnOfficialPrecompiledLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Interpretation:

- if smoke passes, keep the lane combination as the current cloud winner
- if smoke fails because the screen went back to keyguard or the session dozed, wake or unlock once and rerun exactly one more time
- if smoke fails again for environment reasons, stop claiming full app smoke and fall back to strict-only evidence
- if smoke fails for app state or transcript reasons, capture evidence and continue to Step 8 only if the app still launches

- [ ] **Step 8: Run one user-like adb flow for evidence, not discovery**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\BKMeeting
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 logcat -c
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell am start -n com.navis.bkacs/.MainActivity
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell uiautomator dump /sdcard/phase8-ui-start.xml
& 'D:\dev\android_sdk\platform-tools\adb.exe' -H 127.0.0.1 -P 15037 shell screencap -p /sdcard/phase8-start.png
```

Then drive exactly one sample run:

- wake or unlock if needed
- tap `TEST SAMPLE`
- wait for a mid-run partial screenshot and UI dump
- wait for final result or timeout
- pull `logcat`, screenshots, and `uiautomator` XML into the Phase 8 artifact folder

This step is for evidence only. Do not begin ad hoc UI experimentation during the cloud session.

- [ ] **Step 9: Record the decision in the report before closing the session**

The report must capture:

- chosen primary VPCD lane
- fallback VPCD lane
- exact source bundle paths used
- APK paths installed
- strict VPCD result
- strict Zipformer result
- smoke result and whether retry was needed
- user-like flow result
- `punctuationPromotionMs`, `rawFinalVisibleMs`, `finalMs` if available
- whether the primary lane remains the winner or fallback had to be promoted

**Task 7 success gate:**

- the cloud session can be executed from top to bottom without inventing new steps
- `A4` primary and `A1` fallback have explicit pivot rules
- strict punctuation validation happens before any app-level time is spent
- smoke and user-like evidence are treated as confirmation, not discovery
- every session ends with a written winner/fallback decision

**Default cloud decision tree:**

1. `A4 strict pass` + `Zipformer strict pass` + `smoke pass` => keep `A4` as primary cloud winner
2. `A4 strict pass` + `Zipformer strict pass` + `smoke env fail` => keep `A4` as strict-confirmed winner, note smoke blocked by environment
3. `A4 strict fail` => rebuild/sync `A1`, rerun Steps 2-7
4. `A1 strict fail` => end session and return to local work
5. `strict pass` + `user-like flow unacceptable` => keep evidence, do not pivot blindly; decide next local task from the report

## Verification Commands

Run after each completed task unless the task says otherwise:

```powershell
cd D:\DS-AI\BKMeeting-Research\python-model-test
pytest test\test_aihub_phase7.py test\test_vpcd_quantize_aihub.py test\test_aihub_evaluation.py -q -p no:cacheprovider

cd D:\DS-AI\BKMeeting-Research\BKMeeting
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

For any surviving artifact candidate:

```powershell
cd D:\DS-AI\BKMeeting-Research\python-model-test
python scripts/eval_vpcd_golden.py --bundle-root <candidate-root> --label <candidate-label>
python scripts/eval_vpcd_latency.py --bundle-root <candidate-root> --label <candidate-label>
```

## Exit Criteria

- [ ] punctuation-only latency baseline exists on host and Android
- [ ] fixed-shape shrink candidate matrix exists and is reproducible
- [ ] every VPCD candidate is classified `GREEN`, `YELLOW`, or `RED`
- [ ] at least one `GREEN` artifact lane beats the control by at least `35%` in punctuation-only latency
- [ ] at least one app-level VPCD lane beats current `Phase 6` punctuation latency by at least `50%`
- [ ] one runtime strategy on top of `A4` has been selected locally
- [ ] the fallback path for the next cloud session has been frozen explicitly
- [ ] the heavy artifacts and Android-ready bundle for the chosen lane(s) have been rebuilt and staged locally
- [ ] one primary and one fallback VPCD lane are ready for the next Snapdragon/cloud-device validation pass
