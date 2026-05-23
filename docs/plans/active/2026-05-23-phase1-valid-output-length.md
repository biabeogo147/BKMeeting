# Phase 1 Valid Output Length Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prove and remove padded-tail decode waste by consuming the encoder's real output-length tensor and using that runtime value as the decoder time horizon instead of the padded output shape alone.

**Architecture:** Keep Phase 1 narrow. Do not change beam size, partial policy, punctuation behavior, or `decodePartial()` incrementality yet. Only improve how many encoder timesteps the decoder is allowed to consume. The implementation should strengthen `OnnxModelInspector` classification for encoder output vs encoder output length, thread the actual length tensor through `BeamSearchTransducerDecoder.encodeFeatures(...)`, and extend the benchmark summary so Phase 1 can be compared against Phase 0 numerically.

**Tech Stack:** Android Java, ONNX Runtime Android, JUnit4, Android instrumentation, ADB, PowerShell benchmark helpers.

---

## Scope Lock

Phase 1 must not:

- change beam size
- change punctuation placement
- change model assets
- change partial throttling policy
- change QNN provider options
- attempt incremental decode reuse beyond what already exists

Phase 1 is complete only when:

- runtime consumes the encoder output-length tensor when present
- unit tests prove padded tail is no longer decoded
- the emulator benchmark is rerun and compared against the committed Phase 0 baseline

---

## Files And Responsibilities

### Runtime

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/OnnxModelInspector.java`
  - make encoder output vs encoder output length classification more deterministic
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
  - resolve decoder horizon from the runtime length tensor

### Tests

- Modify: `app/src/test/java/com/navis/bkacs/asr/model/OnnxModelInspectorTest.java`
  - cover classifier behavior when tensor type/rank disagree with names
- Modify: `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
  - prove runtime length wins over padded shape

### Benchmark / reporting

- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
  - emit derived metrics for valid steps and decode steps per meaningful partial
- Create: `docs/improvement-process/phase1-2026-05-23-valid-output-length.md`
  - summarize Phase 0 vs Phase 1 numbers and acceptance outcome

---

## Baseline To Beat

Canonical Phase 0 baseline:

- `artifacts/perf/20260523-phase0-baseline-112414/summary.md`

Phase 0 reference numbers:

- `ttfpMs` median `141`, p95 `199`
- `finalMs` median `49734`, p95 `50748`
- `meaningfulPartialCount` median `14`
- `cumulativeDecodeSteps` median `2515`
- `decoderSessionRuns` median `12511`
- `postProcessMsTotal` median `32600`

Phase 1 should not claim success based on anecdotal UX only. It must compare against those numbers.

---

## Task 1: Add Failing Unit Tests First

**Files:**

- Modify: `app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/OnnxModelInspectorTest.java`

- [ ] **Step 1: Add a failing decoder-horizon test**

Add a unit test proving that when:

- encoder frames are padded to a larger fixed shape
- encoder length tensor says only a smaller prefix is valid

then the resolved decode horizon equals the runtime valid length, not the padded frame count.

- [ ] **Step 2: Add a failing lens-extraction test**

Cover at least:

- `long[] {251}` -> resolved length `251`
- `int[] {251}` -> resolved length `251`
- `null` or empty tensor -> fallback length retained

- [ ] **Step 3: Strengthen classifier tests**

Add a case proving `OnnxModelInspector` prefers:

- rank-3 floating output for `encoderOutput`
- rank-1 integral output for `encoderOutputLens`

even if names are generic.

- [ ] **Step 4: Run unit tests and verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.model.OnnxModelInspectorTest" --no-daemon
```

Expected:

- tests fail because runtime length resolution is not implemented yet

---

## Task 2: Implement Runtime Valid-Length Consumption

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/OnnxModelInspector.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`

- [ ] **Step 1: Make classifier deterministic**

Update `classifyEncoderOutputs(...)` so it explicitly prefers:

- floating rank-3 tensor for `encoderOutput`
- integral rank-1 tensor for `encoderOutputLens`

before falling back to name heuristics.

- [ ] **Step 2: Resolve valid length from encoder result**

Inside `encodeFeatures(...)`:

- read `ioSpec.encoderOutput`
- optionally read `ioSpec.encoderOutputLens`
- resolve `encoderOutputLen` from the runtime length tensor when present
- clamp the resolved length to the available frame buffer length

- [ ] **Step 3: Keep fallback behavior safe**

If the runtime length tensor is absent, malformed, or empty:

- preserve current fallback behavior using shape-derived length

- [ ] **Step 4: Run unit tests and verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.decoder.BeamSearchTransducerDecoderTest" --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.model.OnnxModelInspectorTest" --no-daemon
```

Expected:

- both test targets pass

---

## Task 3: Extend Benchmark Summary With Phase 1 Diagnostics

**Files:**

- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`

- [ ] **Step 1: Add derived metrics**

Per run and in aggregate, compute:

- `cumulativeValidEncoderSteps`
- `avgValidStepsPerMeaningfulPartial`
- `avgDecodeStepsPerMeaningfulPartial`

These are allowed to use:

- `cumulativeValidEncoderSteps / meaningfulPartialCount`
- `cumulativeDecodeSteps / meaningfulPartialCount`

for Phase 1, because they are consistent with the current Phase 0 counter model.

- [ ] **Step 2: Re-run summary on the Phase 0 artifact**

Run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1 -RunRoot .\artifacts\perf\20260523-phase0-baseline-112414
```

Expected:

- summary files regenerate successfully with the new derived metrics

---

## Task 4: Verify On Emulator And Capture Phase 1 Evidence

**Files:**

- No new source files required beyond previous tasks

- [ ] **Step 1: Run the full local verification set**

Run:

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
```

- [ ] **Step 2: Re-run instrumentation smoke**

Run:

```powershell
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

- [ ] **Step 3: Capture a new benchmark session**

Run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild
```

Record the resulting session folder under `artifacts/perf/<date>-phase1-valid-output-length-*`.

---

## Success Gate

Phase 1 is successful only if all of these are true:

- runtime valid-length consumption is covered by unit tests
- benchmark harness remains green
- `cumulativeDecodeSteps` median decreases vs Phase 0
- `avgDecodeStepsPerMeaningfulPartial` median decreases vs Phase 0
- `ttfpMs` median does not regress by more than `10%`
- `finalMs` median does not regress by more than `5%`

Stretch goal:

- `ttfpMs` median improves by at least `10%`

If decode-step metrics do not improve, Phase 1 must be marked inconclusive instead of successful.

---

## Report Output

After verification, write:

- `docs/improvement-process/phase1-2026-05-23-valid-output-length.md`

The report must include:

- commands run
- Phase 0 summary path
- Phase 1 summary path
- before/after table
- percentage deltas
- conclusion: `pass`, `mixed`, or `inconclusive`
