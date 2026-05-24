# Phase 7 Quantization And Artifact Refresh Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Regenerate ASR and punctuation artifacts with stronger quantization candidates, then choose a winning artifact lane based on correctness, packaging, emulator-safe latency signals, and later Snapdragon/QNN validation.

**Architecture:** `Phase 7` is intentionally model-centric, not app-contract-centric. The app-side final-path split from `Phase 6` must already be stable before this phase begins. The phase evaluates quantized artifact families in isolation, first on host/emulator-safe signals, then on real Snapdragon/QNN device evidence when available.

**Tech Stack:** Qualcomm AI Hub / Workbench artifact generation, ONNX Runtime Android, QNN official lane, bundle manifests, PowerShell benchmark tooling, emulator correctness checks, deferred Snapdragon validation.

---

## Why Phase 7 Exists Separately

Model quantization and app-flow refactors should not be mixed in one benchmark step.

`Phase 6` answers:

- how much latency belongs to final-path app logic
- whether raw final should be shown before punctuation
- whether async final promotion improves UX

`Phase 7` answers:

- whether stronger quantization changes runtime behavior enough to matter
- whether Zipformer should expand quantization beyond the current encoder-focused lane
- whether VPCD should quantize more layers or use a stronger recipe

Keeping them separate makes the results explainable.

## Quantization Questions This Phase Must Answer

### Zipformer

- Should the project stay with an encoder-heavy quantized lane?
- Or should it regenerate artifacts that also quantize `decoder` and `joiner`?
- If `decoder` and `joiner` are quantized, does the gain justify any text-quality risk?

### VPCD

- Does stronger or broader layer quantization materially reduce punctuation cost?
- If yes, does punctuation/casing quality remain acceptable on the canonical sample set?

### Packaging and runtime

- Does the new artifact family reduce bundle size or session-load cost enough to matter?
- Does it stay compatible with the current official Android QNN lane?

## Non-Goals

This phase does **not**:

- redesign the UI contract from `Phase 6`
- claim Snapdragon wins without a Snapdragon run
- change provider knobs and artifact recipes in the same benchmark row unless the experiment matrix explicitly says so

## File Map

### Experiment definition and artifact generation

- Modify: `python-model-test/On_device_Ai_option1_pilots.ipynb`
- Create: `docs/qnn/realtime-experiment-matrix.md`

### Shipping or candidate artifact metadata

- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/io_contract.json`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/io_contract.json`

### Runtime checks and benchmark reporting

- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`

---

## Task 1: Write The Quantization Experiment Matrix

**Purpose:** Freeze the candidates and metrics before rebuilding any artifacts.

**Files:**
- Create: `docs/qnn/realtime-experiment-matrix.md`
- Modify: `python-model-test/On_device_Ai_option1_pilots.ipynb`

- [ ] **Step 1: Define the candidate lanes**

At minimum include:

- `Zipformer current lane`
- `Zipformer quantized decoder/joiner lane`
- `Zipformer alternate quant recipe lane` if supported by the tooling
- `VPCD current lane`
- `VPCD broader-layer quant lane`

- [ ] **Step 2: Define accept/reject metrics for each lane**

At minimum:

- canonical sample text correctness
- emulator `ttfpMs`
- emulator `rawFinalVisibleMs` and `punctuatedFinalVisibleMs` once `Phase 6` is live
- bundle/package size
- session creation time
- strict QNN readiness when device access returns

- [ ] **Step 3: Define non-comparable dimensions explicitly**

The matrix must state which comparisons are valid on emulator and which require Snapdragon.

**Task 1 success gate:**

- every candidate has a recipe description
- every candidate has an accept/reject rule
- the matrix states exactly which claims are legal before device validation

---

## Task 2: Regenerate Candidate Zipformer Artifacts

**Purpose:** Test whether quantizing `decoder` and `joiner` is worth it instead of leaving them on the older lane.

**Files:**
- Modify: `python-model-test/On_device_Ai_option1_pilots.ipynb`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/io_contract.json`

- [ ] **Step 1: Regenerate the current-reference candidate**

This is the unchanged control lane used to compare the new quantized candidates.

- [ ] **Step 2: Regenerate a Zipformer lane with quantized `decoder` and `joiner`**

Keep the recipe explicit in the experiment matrix.

- [ ] **Step 3: Record artifact metadata**

At minimum capture:

- file sizes
- quantization recipe
- whether encoder, decoder, and joiner are all covered
- input/output contract changes

**Task 2 success gate:**

- candidate manifests are valid
- candidate artifacts can be loaded by the current app lane
- no contract mismatch is introduced silently

---

## Task 3: Regenerate Candidate VPCD Artifacts

**Purpose:** Test whether stronger or broader quantization can reduce punctuation cost without harming final readability.

**Files:**
- Modify: `python-model-test/On_device_Ai_option1_pilots.ipynb`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/io_contract.json`

- [ ] **Step 1: Regenerate the current-reference VPCD lane**

- [ ] **Step 2: Regenerate a broader-layer or stronger-quant VPCD lane**

The matrix must say exactly what “broader” means for this model.

- [ ] **Step 3: Record punctuation-specific metadata**

At minimum:

- artifact size
- max decode length assumptions
- any contract or vocabulary changes

**Task 3 success gate:**

- candidate punctuation artifacts load successfully
- no silent tokenizer/contract drift is introduced

---

## Task 4: Run Host/Emulator-Safe Comparison

**Purpose:** Narrow the candidate set before any Snapdragon-dependent claims.

**Files:**
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

- [ ] **Step 1: Add candidate labeling to benchmark artifacts**

- [ ] **Step 2: Run the canonical emulator benchmark on each candidate lane**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase7-<candidate-label>
```

- [ ] **Step 3: Compare correctness and local metrics**

The report must include:

- text parity or acceptable diff notes
- package and artifact size deltas
- session creation/load deltas
- emulator benchmark deltas

**Task 4 success gate:**

- at least one candidate is selected for Snapdragon validation
- at least one candidate is rejected with explicit reasons

---

## Task 5: Deferred Snapdragon/QNN Validation

**Purpose:** Promote only the artifact lane that really wins on the target hardware.

**Files:**
- Modify: `docs/improvement-process/phase7-<date>-quantization-and-artifact-refresh.md`

Blocked until device access returns.

- [ ] **Step 1: Install the winning candidate on `qnnOfficialArm64`**
- [ ] **Step 2: Run strict QNN checks**
- [ ] **Step 3: Run the same benchmark protocol on device**
- [ ] **Step 4: Decide whether to promote or reject the candidate**

**Task 5 success gate:**

- the promoted candidate beats the previous Snapdragon baseline by the thresholds defined in the matrix
- strict QNN tests remain green
- final text quality remains acceptable

---

## What Phase 7 Will Do Next

In plain language, this quantization phase will:

1. write down exactly which stronger quantization candidates are worth trying
2. regenerate Zipformer artifacts that include `decoder` and `joiner` experiments
3. regenerate VPCD artifacts with broader quantized coverage
4. use emulator-safe evidence to narrow the field
5. only then use Snapdragon runs to decide what actually becomes the new shipping lane
