# Phase 2 Incremental Partial Decode Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reduce realtime partial cost by stopping `decodePartial()` from re-decoding the entire segment from timestep `0` on every meaningful partial update.

**Architecture:** Phase 2 should not attempt a risky "fully streaming rewrite" in one jump. Instead, it should introduce explicit decoder progress checkpoints, prove when cached partial state can be reused safely, and then move from `full re-decode` to `resume-from-checkpoint + bounded overlap` on the sample/live partial path. This keeps transcript correctness reviewable while still attacking the biggest shared-path waste left after Phase 0.

**Tech Stack:** Android Java, ONNX Runtime Android, JUnit4, Android instrumentation, ADB, PowerShell benchmark helpers.

---

## Scope Lock

Phase 2 must not:

- change beam size yet
- change punctuation placement
- change QNN provider options
- change model assets
- remove the ability to fall back to full decode when confidence/safety checks fail

Phase 2 is complete only when:

- `decodePartial()` no longer always restarts from timestep `0`
- no-new-work partial calls return cached results without re-running decode
- benchmark evidence shows lower decode work than the current baseline

---

## Starting Point

Current live app behavior is using:

- `app/src/main/baseassets/asr_config.json`
  - `inference.enablePhase1 = false`

So the active comparison point for Phase 2 remains the current Phase 0-like runtime path.

Reference evidence:

- Phase 0 baseline:
  - `artifacts/perf/20260523-phase0-baseline-112414/summary.md`
- Phase 1 report:
  - `docs/improvement-process/phase1-2026-05-23-valid-output-length.md`

Current problem statement:

- `decodePartial()` still reruns encoder + decoder for the whole accumulated segment
- `cumulativeDecodeSteps` median is `2515`
- `decoderSessionRuns` median is `12511`
- `avgDecodeStepsPerMeaningfulPartial` median is `179.64`

---

## Design Constraints

There is one major technical risk to respect:

- the encoder output for a later partial may not be prefix-stable for all earlier timesteps

Because of that, Phase 2 must use a **conservative incremental strategy**:

1. keep the current full-decode path as a correctness fallback
2. capture decoder checkpoints at timestep boundaries
3. resume from a prior checkpoint only with a bounded re-decode overlap
4. verify transcript parity against the current path before claiming success

The target is not "never revisit old timesteps again"; the target is "stop redoing the whole segment every time."

---

## Files And Responsibilities

### Runtime hot path

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`

### Tests

- Create: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

### Benchmark/reporting

- Reuse: `tools/perf/run-android-realtime-benchmark.ps1`
- Reuse: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create after completion:
  - `docs/improvement-process/phase2-<date>-incremental-partial-decode.md`

---

## Task 0: Freeze A Fresh Pre-Phase2 Reference

- [ ] **Step 1: Confirm the active config**

Verify `app/src/main/baseassets/asr_config.json` still contains:

```json
"enablePhase1": false
```

- [ ] **Step 2: Regenerate summary if needed**

Run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1 -RunRoot .\artifacts\perf\20260523-phase0-baseline-112414
```

This is the comparison baseline unless a newer explicit pre-phase2 session is captured.

---

## Task 1: Add RED Tests For Incremental Decode State

### 1.1 Decoder checkpoint tests

**Files:**

- Modify: `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`

- [ ] **Step 1: Add a failing test for beam checkpoint copy safety**

Prove that a stored checkpoint:

- preserves token history
- preserves token timestamps
- remains independent when resumed and mutated later

- [ ] **Step 2: Add a failing test for resume timestep selection**

Add a helper contract like:

- `resumeStep = max(0, lastDecodedStep - overlapSteps)`

Test at least:

- small overlap
- zero overlap
- short utterance smaller than overlap

### 1.2 Engine contract tests

**Files:**

- Create: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`

- [ ] **Step 3: Add a failing test for cached partial reuse**

Test behavior:

- second `decodePartial()` call with no new features must not increase decode-step work

- [ ] **Step 4: Add a failing test for resumed partial decode**

Test behavior:

- when new features are appended after a prior partial,
- next partial decode should report fewer decode steps than a forced full decode of the whole same segment

This test can use test doubles / synthetic counters. It does not need real ONNX execution.

- [ ] **Step 5: Verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --tests "com.navis.bkacs.asr.model.StreamingInferencePerfContractTest" --no-daemon
```

Expected:

- failure because checkpoint/resume behavior is not implemented yet

---

## Task 2: Introduce Decoder Checkpoints

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`

- [ ] **Step 1: Add explicit checkpoint data structure**

Minimum contents:

- `timeStep`
- deep-copied `beams`

Optional but acceptable:

- cached best-beam token prefix metadata

- [ ] **Step 2: Emit checkpoints during decode**

Requirements:

- store checkpoints every timestep or at a configurable stride
- keep only the latest useful checkpoints for the current segment

- [ ] **Step 3: Add resume API**

Example shape:

- `restoreCheckpoint(DecodeCheckpoint checkpoint, int resumeStep)`

The API must leave the decoder ready to continue `decodeStep()` from `resumeStep`.

---

## Task 3: Teach `StreamingInferenceEngine` To Resume Partial Decode

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`

- [ ] **Step 1: Track progress markers**

At minimum:

- `lastDecodedTimeStep`
- `lastPartialFeatureCount`
- `lastPartialSegmentEndMs`
- `lastCheckpoint`
- `lastPartialDecodedTokens`

- [ ] **Step 2: Split full path from resumed path**

Add internal branches:

- `runFullPartialDecode(...)`
- `runResumedPartialDecode(...)`

Rules:

- no prior checkpoint => full path
- no new features => cached result
- new features + checkpoint available => resumed path

- [ ] **Step 3: Use bounded overlap**

Do not resume exactly at `lastDecodedTimeStep`.

Instead:

- choose `resumeStep = max(0, lastDecodedTimeStep - overlapSteps)`

Start with a conservative fixed overlap, for example `8` or `16` timesteps.

- [ ] **Step 4: Preserve full-decode fallback**

If resume prerequisites are not met or any invariant breaks:

- log/debug count it
- fall back to the current full path

---

## Task 4: Extend Perf Metrics For Resume Behavior

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`

- [ ] **Step 1: Add incremental-path counters**

Add at least:

- `partialReuseHitCount`
- `partialResumeCount`
- `partialFullDecodeFallbackCount`
- `resumedDecodeStepsSavedEstimate`

- [ ] **Step 2: Surface them in summary**

Per run and aggregate:

- median partial reuse count
- median partial resume count
- fallback count

These numbers are required to explain whether a benchmark changed because the resumed path actually activated.

---

## Task 5: Verify UI And Benchmarks On Emulator

### 5.1 Functional verification

- [ ] **Step 1: Run local verification**

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
```

- [ ] **Step 2: Run instrumentation smoke**

```powershell
adb -s emulator-5554 install -r app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk
adb -s emulator-5554 install -r app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

### 5.2 Performance verification

- [ ] **Step 3: Capture a Phase 2 session**

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase2-incremental-partial-decode
```

- [ ] **Step 4: Compare against baseline**

Use:

- `artifacts/perf/20260523-phase0-baseline-112414/summary.md`
- `artifacts/perf/<phase2-session>/summary.md`

---

## Success Gate

Phase 2 is successful only if all of these are true:

- `avgDecodeStepsPerMeaningfulPartial` median drops by at least `25%`
- `decoderSessionRuns` median drops by at least `20%`
- `ttfpMs` median does not regress by more than `10%`
- `finalMs` median improves or stays within `+5%`
- `meaningfulPartialCount` stays non-zero
- smoke/instrumentation tests remain green

Stretch targets:

- `avgDecodeStepsPerMeaningfulPartial` drops by `35%+`
- `finalMs` median improves by `10%+`

If the resumed path almost never activates or falls back too often, the result must be marked `mixed` or `inconclusive`, not `pass`.

---

## Report Output

After implementation, write:

- `docs/improvement-process/phase2-<date>-incremental-partial-decode.md`

The report must include:

- commands run
- session label used
- baseline summary path
- Phase 2 summary path
- before/after table
- resume/reuse/fallback counters
- conclusion: `pass`, `mixed`, or `inconclusive`
