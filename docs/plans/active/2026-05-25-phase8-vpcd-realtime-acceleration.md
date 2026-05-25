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

---

## Task 4: Add Runtime Shrink Lanes Only If Artifact Wins Are Not Enough

**Purpose:** Reduce punctuation cost further by reducing the amount of transcript processed in one pass.

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`

- [ ] **Step 1: Add explicit runtime strategy config**

At minimum support:

- `FULL_TRANSCRIPT`
- `TAIL_WINDOW`
- `OVERLAP_CHUNKS`
- `FAST_PROMOTE_THEN_REFINE`

- [ ] **Step 2: Implement deterministic chunking and stitching**

Chunking must be reproducible and testable. It must never reorder text or duplicate overlapping spans in the merged output.

- [ ] **Step 3: Benchmark runtime lanes on the surviving artifact winner**

Promote only if:

- quality stays `GREEN`, or at worst `YELLOW` with zero critical regressions
- app-level `punctuationPromotionMs` improves by at least `40%` vs artifact-only control

**Task 4 success gate:**

- at least one runtime shrink lane beats the pure-artifact control meaningfully
- chunk merge correctness is test-protected

---

## Task 5: Run Full App Benchmarks On The Best Two VPCD Lanes

**Purpose:** Bring punctuation-only wins back into the real app path.

**Files:**
- Modify: `tools/perf/run-android-realtime-benchmark.ps1`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/QnnOfficialPrecompiledLaneSmokeTest.java`
- Modify: `docs/improvement-process/phase8-<date>-vpcd-realtime-acceleration.md`

- [ ] **Step 1: Wire the primary candidate into app config**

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

- [ ] **Step 3: Keep the fallback lane ready**

The fallback lane must remain packageable and benchmarkable, even if it is not the winner.

**Task 5 success gate:**

- app-level `punctuationPromotionMs` drops by at least `50%` vs current `Phase 6`
- final text remains acceptable under the golden rules
- one primary + one fallback lane are ready for the next cloud-device session

---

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
- [ ] one primary and one fallback VPCD lane are ready for the next Snapdragon/cloud-device validation pass
