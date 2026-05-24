# Phase 7 Quantization And Artifact Refresh Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reduce the true punctuation bottleneck by running a VPCD-first quantization program with multiple candidate lanes, while separately preparing Zipformer `decoder` and `joiner` lanes that can move onto QNN/NPU without sacrificing transcript fidelity.

**Architecture:** `Phase 7` is split into two tracks that share one hard gate: no quantized candidate is allowed to advance unless its output stays close enough to the golden sample set. Track A attacks `VPCD` first because current reruns show its cost dominates final latency. Track B works on Zipformer artifact coverage so `decoder` and `joiner` are no longer pinned to the CPU lane. Promotion happens only after host/emulator golden checks pass, then device/NPU validation can confirm the same winner on Snapdragon.

**Tech Stack:** Qualcomm AI Hub / Workbench, local AIMET quantization artifacts, ONNX Runtime Android, QNN official lane, `golden_samples.jsonl`, `expected_outputs.jsonl`, PowerShell benchmark tooling, emulator QA, deferred Snapdragon validation.

## Control Evidence Rule

Every Phase 7 lane now carries two linked evidence surfaces:

1. `Host-side golden gate`
   - must run on a CPU-loadable source bundle under `python-model-test/build/...`
   - this is the only place where exact-match, normalized-CER, and critical-regression gates are enforced
2. `Compiled artifact evidence`
   - comes from the shipping `precompiled_qnn_onnx` bundle under `BKMeeting/modelassets/...`
   - plus AI Hub `prepared-artifact`, `compile-run`, `live-run`, and `hybrid-run` records

This split is required because the shipping `precompiled_qnn_onnx` bundles contain `QNNContext` artifacts and cannot be loaded host-side with plain `CPUExecutionProvider`.

---

## Why Phase 7 Is Now VPCD-First

Fresh reruns on the **current metric schema** show:

- `phase2-phase3 postProcessMsTotal median = 37426`
- `phase6 punctuationPromotionMs median = 37399`

Reference:

- [phase stack comparison](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/improvement-process/phase-stack-comparison-2026-05-24.md)

That means:

1. the punctuation cost is real in both stacks
2. `Phase 6` did not materially increase VPCD inference cost
3. the biggest remaining latency win now has to come from the **VPCD artifact lane itself**

So `Phase 7` must spend most of its budget on punctuation-model quantization first.

Zipformer still matters, but it is now the secondary track:

- not because ASR is perfect
- but because the main decode path is no longer the biggest user-visible bottleneck

## Hard Promotion Rule

No candidate may be promoted only because it is faster.

**A quantized candidate passes only if its output stays close enough to the golden sample set.**

This phase is intentionally fail-closed:

- if quality is ambiguous, reject the lane
- if a lane is fast but shifts punctuation/date/number/name output in unacceptable ways, reject the lane
- if a lane is promising but cannot be judged on emulator, keep it as a diagnostic candidate only and do not promote it

## Golden-Sample Pass Criteria

### VPCD pass gate

Use [golden_samples.jsonl](/D:/DS-AI/BKMeeting-Research/BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl) as the source of truth.

For the host-side golden gate, run against the CPU-loadable control source bundle:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128`

A VPCD candidate passes host-side quality only if all of these hold:

1. the canonical sample `"chào các bạn hôm nay..."` matches the expected punctuated output exactly after whitespace normalization
2. overall exact-match rate across the golden set is at least `95%`
3. normalized character error rate across the golden set is at most `1%`
4. there are **zero** critical regressions in:
   - sentence-final punctuation
   - date / number formatting
   - proper-name capitalization
5. if a candidate changes punctuation style but still looks “reasonable”, it still fails unless the expected output file is updated by explicit human approval

### Zipformer pass gate

Use [expected_outputs.jsonl](/D:/DS-AI/BKMeeting-Research/BKMeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/expected_outputs.jsonl) as the source of truth.

For the host-side golden gate, run against the CPU-loadable control source bundle:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/model_bundle/zipformer/fp32`

A Zipformer candidate passes host-side quality only if all of these hold:

1. `sample-1` matches the expected transcript exactly after normalization of whitespace and Unicode separators
2. any auxiliary expected-output fixtures stay exact after the same normalization
3. there are **zero** critical regressions in:
   - dates
   - numbers
   - names
   - repeated or dropped words
4. if exact match fails, the lane is rejected unless the mismatch is understood and explicitly approved

## Legal Claims By Environment

### Emulator-safe claims

On emulator we are allowed to claim:

- artifact loads successfully
- session initializes successfully
- golden sample quality passes or fails
- package size changes
- `ttfpMs`, `finalMs`, `postProcessMsTotal`, `punctuationPromotionMs`, `rawFinalVisibleMs` deltas

### Not legal on emulator

On emulator we are **not** allowed to claim:

- true NPU speedup
- true QNN HTP speedup for `decoder` / `joiner`
- production Snapdragon latency win

### Device-required claims

These require a real Snapdragon run later:

- `decoder` and `joiner` truly running on QNN/NPU
- real VPCD latency win on target hardware
- final shipping candidate for `qnnOfficialArm64`

## Lane Matrix To Evaluate

### Track A: VPCD candidate lanes

The phase must evaluate these lanes in order, because VPCD is the dominant bottleneck.

#### `VPCD-L0-control`

- Current shipping control
- Source:
  - [bundle_manifest.json](/D:/DS-AI/BKMeeting-Research/BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/bundle_manifest.json)
- Current recipe:
  - `QDQ`
  - `activation_type = quint16`
  - `weight_type = quint8`
  - `preset = sd8g2_balanced`

#### `VPCD-L1-parity-matmul-only`

- Existing local AIMET quality-parity candidate already referenced by the notebook
- Source root seen in the notebook:
  - `build/quantize/vpcd/local_aimet/wint8_aint16_min_max_local_quality_parity`
- Intent:
  - keep quality very close to control
  - only quantize the currently-approved MatMul set

#### `VPCD-L2-decoder-expanded`

- Expand quantized coverage deeper into decoder-side projections beyond the parity set
- Still target:
  - `int8 weights`
  - `int16 activations`
  - `min_max`
- Intent:
  - reduce decoder-side punctuation cost while staying close to L1 quality

#### `VPCD-L3-broader-attention-ffn`

- Expand quantization to a wider decoder attention / feed-forward layer set
- Still prefer `int8/int16` before trying anything more aggressive
- Intent:
  - force a real latency move if L2 is still too slow

#### `VPCD-L4-aggressive-int8`

- Optional final aggressive lane
- Only attempt if L1-L3 remain too slow
- Candidate example:
  - `int8 activations + int8 weights`
- Intent:
  - test the upper bound of performance
- Default expectation:
  - likely fail quality more often

### Track B: Zipformer candidate lanes

Zipformer is secondary in Phase 7, but still important because `decoder` and `joiner` are still CPU-only in the current manifest.

#### `ZIP-L0-control`

- Current shipping control
- Encoder:
  - `precompiled_qnn_onnx`
- Decoder:
  - `cpu_onnx`
- Joiner:
  - `cpu_onnx`

#### `ZIP-L1-decoder-qnn`

- Keep encoder as current control
- Quantize and stage a candidate where `decoder` is QNN-compatible / QNN-precompiled
- `joiner` remains CPU

#### `ZIP-L2-decoder-joiner-qnn`

- Keep encoder as current control
- Quantize and stage a candidate where both `decoder` and `joiner` are QNN-compatible / QNN-precompiled

#### `ZIP-L3-all-three-cohesive`

- Optional only if the toolchain supports it cleanly
- Quantize all of:
  - encoder
  - decoder
  - joiner
- Use a consistent recipe family

## File Map

### Experiment definition

- Modify: `docs/plans/active/2026-05-24-phase7-quantization-and-artifact-refresh.md`
- Create: `docs/qnn/phase7-lane-matrix.md`
- Create: `docs/improvement-process/phase7-<date>-quantization-and-artifact-refresh.md`

### Notebook and quantization entrypoints

- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/On_device_Ai_option1_pilots.ipynb`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_vpcd_golden.py`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_zipformer_golden.py`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/collect_phase7_candidate_metadata.py`

### Artifact metadata and shipping integration

- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/io_contract.json`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/io_contract.json`

### Benchmark / reporting

- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create: `tools/perf/run-phase7-candidate-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

---

## Task 1: Freeze The Candidate Matrix And Golden Rules

**Purpose:** Prevent moving targets. Lock the lanes, gates, and legal claims before building anything.

**Files:**
- Create: `docs/qnn/phase7-lane-matrix.md`
- Modify: `docs/plans/active/2026-05-24-phase7-quantization-and-artifact-refresh.md`

- [ ] **Step 1: Write the lane table exactly**

Include:

- `VPCD-L0` through `VPCD-L4`
- `ZIP-L0` through `ZIP-L3`
- recipe intent
- expected risk level
- promotion order

- [ ] **Step 2: Write the golden pass/fail rules exactly**

Include:

- exact-match rules
- normalization rules
- critical-regression rules
- reject conditions

- [ ] **Step 3: Write the environment-claim table**

Explicitly state:

- what emulator can prove
- what only Snapdragon can prove

**Task 1 success gate:**

- the matrix exists
- no candidate lane is “TBD”
- every lane has a clear accept/reject rule

---

## Task 2: Build Golden Evaluation Harnesses Before Any New Candidate Is Promoted

**Purpose:** Make quality the hard gate instead of a hand-wavy visual check.

**Files:**
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_vpcd_golden.py`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_zipformer_golden.py`
- Create: `D:/DS-AI/BKMeeting-Research/python-model-test/scripts/collect_phase7_candidate_metadata.py`

- [ ] **Step 1: Write the failing VPCD golden test harness**

It must read:

- `modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl`

It must output:

- exact-match count
- exact-match rate
- normalized CER
- per-sample diffs
- critical regression flags

- [ ] **Step 2: Run the VPCD harness against `VPCD-L0-control`**

Run:

```powershell
D:\Anaconda\envs\speech2text\python.exe D:\DS-AI\BKMeeting-Research\python-model-test\scripts\eval_vpcd_golden.py --candidate VPCD-L0-control --model-root D:\DS-AI\BKMeeting-Research\python-model-test\build\model_bundle\vpcd\qnn_fixed_1024x128
```

Expected:

- baseline report written
- canonical sample exact
- compiled shipping metadata gathered separately from:
  - `python-model-test/build/aihub/records/vpcd_option1_local_aimet/*`

- [ ] **Step 3: Write the failing Zipformer golden harness**

It must read:

- `modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/expected_outputs.jsonl`

It must output:

- exact-match count
- exact-match rate
- normalized text diff
- critical regression flags

- [ ] **Step 4: Run the Zipformer harness against `ZIP-L0-control`**

Run:

```powershell
D:\Anaconda\envs\speech2text\python.exe D:\DS-AI\BKMeeting-Research\python-model-test\scripts\eval_zipformer_golden.py --candidate ZIP-L0-control --model-root D:\DS-AI\BKMeeting-Research\python-model-test\build\model_bundle\zipformer\fp32 --repo-root D:\DS-AI\BKMeeting-Research\python-model-test
```

Expected:

- baseline report written
- `sample-1` exact
- compiled shipping metadata gathered separately from:
  - `python-model-test/build/aihub/records/zipformer_encoder_option1/*`

**Task 2 success gate:**

- both harnesses exist
- both control lanes pass
- later candidates can now fail automatically instead of by opinion

---

## Task 3: Run The VPCD Quantization Program First

**Purpose:** Attack the actual latency bottleneck before spending time on secondary gains.

**Files:**
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/On_device_Ai_option1_pilots.ipynb`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/io_contract.json`

- [ ] **Step 1: Reproduce `VPCD-L0-control` with the current notebook flow**

Record:

- artifact size
- compile time
- golden pass report
- emulator benchmark label

- [ ] **Step 2: Run `VPCD-L1-parity-matmul-only`**

Use the existing local AIMET parity candidate already referenced in the notebook.

After a lane survives the host-side golden gate, upload that prepared artifact to AI Hub and submit a compile job before it can enter app benchmarks.

- [ ] **Step 3: Run the VPCD golden harness**

If it fails the hard gate:

- reject the lane immediately
- do not integrate it into app benchmarks

- [ ] **Step 4: Run `VPCD-L2-decoder-expanded`**

Expand quantized coverage deeper into decoder-side projections.

This lane also requires a fresh AI Hub compile job before benchmark promotion.

- [ ] **Step 5: Run the VPCD golden harness again**

Fail closed.

- [ ] **Step 6: Run `VPCD-L3-broader-attention-ffn`**

Only if `L1` and `L2` do not hit the latency target. This lane still needs a fresh AI Hub compile job before benchmark promotion.

- [ ] **Step 7: Run `VPCD-L4-aggressive-int8` only if needed**

Only if:

- all safer lanes remain too slow
- and the team accepts higher quality risk

**Task 3 success gate:**

- at least one VPCD lane survives the hard golden gate
- every rejected lane has an explicit failure reason

---

## Task 4: Benchmark Only The VPCD Lanes That Survived Golden

**Purpose:** Avoid wasting emulator runs on obviously bad candidates.

**Files:**
- Create: `tools/perf/run-phase7-candidate-benchmark.ps1`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`

- [ ] **Step 1: Add candidate labeling to the benchmark pipeline**

Every run must record:

- lane name
- model artifact root
- quantization recipe

- [ ] **Step 2: Benchmark each surviving VPCD lane on the `phase2-phase3` stack**

Run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-phase7-candidate-benchmark.ps1 -Serial emulator-5554 -StackLabel phase2-phase3 -CandidateLabel <vpcd-lane> -RunCount 3
```

- [ ] **Step 3: Benchmark the top 1-2 VPCD lanes on the `phase6` stack**

Run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-phase7-candidate-benchmark.ps1 -Serial emulator-5554 -StackLabel phase6 -CandidateLabel <vpcd-lane> -RunCount 3
```

Why:

- `phase2-phase3` remains the best pure latency baseline
- `phase6` exposes `rawFinalVisibleMs` vs `punctuationPromotionMs`

- [ ] **Step 4: Reject any VPCD lane that does not beat control by enough**

Minimum host-side promotion target:

- `postProcessMsTotal` or `punctuationPromotionMs` median improves by at least `25%`
- no quality gate regression

**Task 4 success gate:**

- one VPCD lane is selected as host-side winner
- all others are rejected or kept only as diagnostics

---

## Task 5: Run The Zipformer Coverage Program Second

**Purpose:** Move `decoder` and `joiner` toward QNN/NPU only after the punctuation bottleneck has a leading candidate.

**Files:**
- Modify: `D:/DS-AI/BKMeeting-Research/python-model-test/On_device_Ai_option1_pilots.ipynb`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/io_contract.json`

- [ ] **Step 1: Reproduce `ZIP-L0-control`**

Record:

- current component placement
- current artifact sizes
- current golden-harness results

- [ ] **Step 2: Generate `ZIP-L1-decoder-qnn`**

Only `decoder` moves toward a quantized QNN candidate, then upload and compile that lane on AI Hub before benchmark promotion.

- [ ] **Step 3: Run the Zipformer golden harness**

Fail closed on transcript mismatch.

- [ ] **Step 4: Generate `ZIP-L2-decoder-joiner-qnn`**

Move both `decoder` and `joiner` toward QNN candidates, then upload and compile that lane on AI Hub before benchmark promotion.

- [ ] **Step 5: Run the Zipformer golden harness again**

Reject immediately if the canonical transcript drifts.

- [ ] **Step 6: Attempt `ZIP-L3-all-three-cohesive` only if the toolchain supports it cleanly**

Do not force this lane if it creates contract chaos.

**Task 5 success gate:**

- at least one Zipformer candidate survives the golden gate
- we know whether `decoder` and `joiner` can be moved toward NPU without transcript damage

---

## Task 6: Integrate Only The Winning Candidates Into App Benchmarks

**Purpose:** Prove the selected artifact lanes work in the real app path, not only in notebook evaluation.

**Files:**
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Modify: candidate manifests under `modelassets/...`

- [ ] **Step 1: Swap in the winning VPCD lane**
- [ ] **Step 2: Swap in the surviving Zipformer lane if one exists**
- [ ] **Step 3: Rebuild app and androidTest APKs**

Run:

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
```

- [ ] **Step 4: Run instrumentation and benchmark**

Run:

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-phase7-candidate-benchmark.ps1 -Serial emulator-5554 -StackLabel phase2-phase3 -CandidateLabel promoted-phase7 -RunCount 3
```

**Task 6 success gate:**

- app path stays green
- winning candidate preserves golden quality
- winning candidate beats its control lane on the metric it targeted

---

## Task 7: Deferred Snapdragon / QNN Validation

**Purpose:** Only after host-side evidence is strong, prove the same winner on real hardware.

**Files:**
- Modify: `docs/improvement-process/phase7-<date>-quantization-and-artifact-refresh.md`

- [ ] **Step 1: Install the promoted candidate on `qnnOfficialArm64`**
- [ ] **Step 2: Re-run strict QNN validation**
- [ ] **Step 3: Run the same candidate benchmark on Snapdragon**
- [ ] **Step 4: Promote only if both quality and speed survive**

**Task 7 success gate:**

- strict QNN stays green
- VPCD winner still wins on device
- Zipformer `decoder` / `joiner` lane is confirmed or rejected with evidence

---

## What Phase 7 Will Do Next

In plain language, the next quantization phase will:

1. rerun everything behind hard golden-sample gates
2. spend most of its effort on VPCD because that is the real bottleneck
3. evaluate multiple VPCD lanes from safe to aggressive
4. only keep lanes that stay close enough to golden output
5. separately test how far Zipformer can move `decoder` and `joiner` toward QNN/NPU
6. integrate only the winners back into the app
7. leave final shipping promotion to a later Snapdragon proof step
