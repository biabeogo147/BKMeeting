# `decodePartial()` Optimization Plan

Status: completed on 2026-05-23. The shared sample/live partial-result contract was recovered and verified on the emulator-safe `cpuCompat` lane.

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn `decodePartial()` into a fast, repeatable, user-visible streaming path again, so `TEST SAMPLE` and live microphone mode both show incremental transcript updates without reintroducing the earlier sample-flow slowdown.

**Architecture:** Treat `decodePartial()` as the shared hot path across CPU and QNN lanes. The fix is not "turn partials back on"; it is a staged optimization of the ASR streaming engine so partial decode becomes incremental in both scheduling and compute. First instrument and freeze the current cost, then remove full-segment recomputation, then restore partial UI for sample mode with a bounded emission policy, and only then tune token/timestamp work.

**Tech Stack:** Android Java, ONNX Runtime Android, Java-side beam-search transducer decoder, emulator instrumentation, Robolectric, ADB, Gradle.

---

## Why partial emit was turned off in `TEST SAMPLE`

This was not an arbitrary feature cut. It was a defensive reaction to a real performance regression in the sample path.

### What happened

`TEST SAMPLE` runs prerecorded audio through:

- `StreamingAsrOrchestrator.runSample()`
- `SampleAudioFrameExtractor.extractFramesFromAsset()`
- `runExternalFrames(...)`

The current code path is:

- `runSample()` calls `runExternalFrames(frames, false)` in `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java:173`
- `emitPartialIntervalMs` is `200` in `app/src/main/baseassets/asr_config.json:11`
- sample frames are synthesized with increasing `captureTimeMs` in `app/src/main/java/com/navis/bkacs/asr/audio/SampleAudioFrameExtractor.java:33`

### Why this blew up before

The old sample loop processed prerecorded frames as fast as the CPU could drain them, but `maybeEmitPartial(...)` used the frame's synthetic audio time (`captureTimeMs`) instead of real wall-clock time:

- `maybeEmitPartial(processed.captureTimeMs)` in `StreamingAsrOrchestrator.java:223` and `:233`

So even though playback was offline-fast, the code still believed `200ms` of "audio time" had elapsed every few frames and kept triggering partial decode.

That was catastrophic because `decodePartial()` is currently not incremental:

- it converts the entire `featureBuffer` to a new array on every call
- it re-runs the encoder on the entire segment
- it re-runs beam decoding from timestep `0`

Result:

- sample-mode partials created a decode storm
- `TEST SAMPLE` stretched from a quick sanity action into a multi-minute drain
- partials were disabled for sample mode as a containment move

This containment move fixed completion, but it also removed the visible incremental transcript experience.

---

## Root-cause diagnosis of the current hot path

### Hotspot 1: full feature copy every partial tick

In `StreamingInferenceEngine.decodePartial()`:

- `float[][] features = featureBuffer.toArray(new float[0][])`

File:

- `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java:172`

Cost:

- allocates a new top-level feature matrix every partial
- copies references for all accumulated frames every time
- scales with whole-segment size, not delta size

### Hotspot 2: full encoder rerun every partial tick

Still in `decodePartial()`:

- `decoder.encodeFeatures(features)`

File:

- `StreamingInferenceEngine.java:173`

And in the decoder:

- `BeamSearchTransducerDecoder.encodeFeatures(...)` always resets:
  - `currentTimeStep = 0`
  - `initializeBeams()`

File:

- `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java:65`
- `BeamSearchTransducerDecoder.java:95`
- `BeamSearchTransducerDecoder.java:98`

Cost:

- recomputes encoder output for all features accumulated so far
- wipes any previous decoder progress

### Hotspot 3: full beam decode rerun every partial tick

`decodePartial()` then does:

- `while (decoder.decodeStep()) { ... }`

File:

- `StreamingInferenceEngine.java:175`

Because `encodeFeatures(...)` reset the decoder state, this loops from the beginning of the segment every time.

### Hotspot 4: boxed sample buffering and front-removal churn

In `acceptAudioChunk(...)`:

- samples are appended into `List<Short> sampleBuffer`
- then copied out one by one into a `short[]`
- then `sampleBuffer.subList(0, chunk.length).clear()`

File:

- `StreamingInferenceEngine.java:37`
- `StreamingInferenceEngine.java:98`
- `StreamingInferenceEngine.java:105`
- `StreamingInferenceEngine.java:109`

Cost:

- boxing overhead
- repeated front-removal shifts
- unnecessary churn before inference even starts

### Hotspot 5: partial post-processing work can hide real ASR responsiveness

Even after partial emission is restored, punctuation partials are currently not the default:

- `shouldPostProcessPartial()` depends on `modelConfig.isRealtime`
- punctuation catalog currently constructs models with `isRealtime=false`

Files:

- `StreamingAsrOrchestrator.java:305`
- `app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java:18`

This is not the main performance bottleneck, but it matters for UX contract:

- partial text should appear even when punctuation partials are disabled

---

## Core design decision for the optimization

`decodePartial()` must become incremental-by-delta, not full-recompute-per-tick.

That means we need to optimize two layers separately:

1. Scheduling
   - when partial decode is attempted
   - how often sample mode asks for it
2. Compute
   - what work `decodePartial()` actually redoes
   - how much previous decode state it reuses

If we only fix scheduling, partials will still be expensive.
If we only fix compute, sample mode can still over-call it.

---

## Success criteria

This plan is complete only when all of these are true:

- `TEST SAMPLE` shows non-empty incremental text in `tv_realtime` before final result.
- Live microphone mode still emits partials.
- `decodePartial()` no longer recomputes encoder and beam state for the entire segment on every partial tick.
- The sample path does not regress to the old long-running behavior.
- The optimized path is shared by both `cpuCompat` and `qnnOfficialArm64`.
- The repo has explicit tests for:
  - partial-before-final event ordering
  - sample-mode partial visibility
  - no regression in final result completion

---

## Phase 0: Freeze the current baseline with measurements

### Task 0.1: Add timing instrumentation around `decodePartial()`

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Optional add: `app/src/main/java/com/navis/bkacs/asr/model/StreamingDecodeStats.java`

- [ ] **Step 1: Record coarse timings for each partial call**

Capture at least:

- total `decodePartial()` duration
- feature materialization duration
- encoder duration
- beam decode duration
- token decode/timestamp duration
- feature count processed
- whether result text changed from previous partial

Implementation notes:

- keep this behind a debug flag or lightweight stats helper
- log to `Log.d(...)` or expose a stats object for instrumentation assertions

- [ ] **Step 2: Record sample-mode partial call count**

Add counters for:

- number of `maybeEmitPartial(...)` attempts
- number of actual emitted partial events
- number of partials whose text changed

This will prove whether the optimization reduces redundant decode work, not only latency per call.

### Task 0.2: Add emulator proofs for current intended behavior

**Files:**

- Modify: `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/SampleFlowInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

- [ ] **Step 1: Lock the UI contract**

Add or extend tests so they assert:

- partial text becomes non-empty before final
- final clears realtime text and keeps final text

- [ ] **Step 2: Lock the engine contract**

Instrumentation test should assert:

- `runSample("speech/sample-1.mp3")` emits at least one non-empty `RecognitionEvent.PartialResult`
- then emits a non-empty `RecognitionEvent.FinalResult`

### Baseline commands

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
```

Expected:

- current tests still pass
- new tests initially fail or expose the missing partial behavior

---

## Phase 1: Stop full recomputation inside `decodePartial()`

### Task 1.1: Separate "new audio accepted" from "features already encoded"

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`

- [ ] **Step 1: Introduce incremental state markers**

Add explicit markers such as:

- `encodedFeatureCount`
- `decodedFeatureCount` or `decodedTimeStep`
- `lastEmittedTokenIds`
- `lastPartialText`

Purpose:

- know exactly what portion of the segment has already been encoded/decoded
- avoid using `featureBuffer.size()` as a crude proxy

- [ ] **Step 2: Separate pending features from committed encoder input**

Refactor feature storage so we can distinguish:

- features already consumed by the encoder
- new features appended since the last partial

Potential representations:

- `List<float[]> encodedFeatures` + `List<float[]> pendingFeatures`
- append-only chunk list with offsets
- custom primitive-backed feature queue

Recommendation:

- start with chunk lists and offsets
- do not jump straight to an overly clever structure

### Task 1.2: Make the decoder append encoder output instead of resetting

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`

- [ ] **Step 1: Split `encodeFeatures(...)` into reset and append paths**

Target API direction:

- `resetAndEncodeAll(...)` for cold starts or final rebuild fallback
- `appendEncodedFeatures(...)` for new feature deltas

- [ ] **Step 2: Preserve beam and timestep state across partials**

`decodePartial()` should not call a path that:

- resets `currentTimeStep`
- reinitializes beams

unless a hard recovery/fallback is needed.

- [ ] **Step 3: Add a safe fallback path**

If incremental append is inconsistent:

- fall back to a full rebuild
- record that fallback in debug stats

This protects correctness while letting us land the optimization in stages.

### Task 1.3: Decode only new timesteps

**Files:**

- Modify: `BeamSearchTransducerDecoder.java`
- Modify: `StreamingInferenceEngine.java`

- [ ] **Step 1: Advance beam search only across newly appended encoder frames**

After new encoder output is appended:

- call `decodeStep()` only for newly available timesteps
- keep existing beams as the starting state

- [ ] **Step 2: Reuse previous partial result when no new frames landed**

If no new features were appended since the last partial:

- return cached text/tokens immediately
- do not run encoder or decoder

This alone should eliminate a large class of redundant work.

---

## Phase 2: Reduce Java-side buffering and object churn

### Task 2.1: Remove `List<Short>` from the sample path

**Files:**

- Modify: `StreamingInferenceEngine.java`

- [ ] **Step 1: Replace boxed `sampleBuffer`**

Move from:

- `List<Short>`

to one of:

- `short[]` + head/tail indexes
- `ShortArrayBuffer` helper
- `ShortArrayDeque`-style utility

Goal:

- avoid boxing
- avoid `subList(...).clear()` front-shift cost

- [ ] **Step 2: Avoid per-chunk front copies where possible**

If the implementation still needs a contiguous extraction window:

- copy only the exact chunk needed
- keep the remaining data in-place using indexes

### Task 2.2: Avoid repeated full feature-array materialization

**Files:**

- Modify: `StreamingInferenceEngine.java`

- [ ] **Step 1: Stop calling `featureBuffer.toArray(...)` for every partial**

Only materialize:

- the initial feature batch for a full reset path
- or the delta feature chunk for append mode

- [ ] **Step 2: Keep finalization compatible**

`finalizeSegment()` must still be able to:

- flush any tail samples
- run one final decode
- reuse last partial result if nothing changed

---

## Phase 3: Restore sample-mode partial UX with bounded scheduling

### Task 3.1: Replace the boolean `emitPartials` switch with explicit policy

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`

- [ ] **Step 1: Introduce a partial emission policy enum**

Suggested shapes:

- `LIVE_REALTIME`
- `SAMPLE_THROTTLED`
- `FINAL_ONLY`

This is better than `boolean emitPartials` because sample and live do not have the same constraints.

- [ ] **Step 2: Route live and sample through different schedulers**

Live mode:

- may continue to use tighter cadence

Sample mode:

- should use a coarser cadence
- should prefer "new decoded text" as the emission gate
- must not call `decodePartial()` merely because synthetic capture time advanced

### Task 3.2: Emit partials only when useful

**Files:**

- Modify: `StreamingAsrOrchestrator.java`
- Modify: `StreamingInferenceEngine.java`

- [ ] **Step 1: Add "text changed" gating**

Do not emit a new partial UI event if:

- decoded text is identical to the previous emitted partial

- [ ] **Step 2: Add feature-delta gating**

Do not even attempt partial decode if:

- too few new features arrived since the last successful partial

Suggested first cut:

- gate by a minimum new-frame count
- tune using emulator evidence

### Task 3.3: Keep raw partials independent of punctuation

**Files:**

- Modify: `StreamingAsrOrchestrator.java`
- Inspect: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`

- [ ] **Step 1: Make raw ASR partials first-class**

The partial UX contract should be:

- `tv_realtime` shows raw incremental ASR
- `tv_final` shows final post-processed text

- [ ] **Step 2: Leave realtime punctuation disabled unless explicitly proven cheap enough**

Do not block the optimization on realtime punctuation.

Reason:

- punctuation partials are a second-order improvement
- `decodePartial()` performance is the primary scoring path

---

## Phase 4: Tighten token/timestamp cost after the big wins

### Task 4.1: Cache token decoding work

**Files:**

- Modify: `StreamingInferenceEngine.java`
- Optional add: tokenizer helper/cache

- [ ] **Step 1: Avoid re-decoding unchanged token sequences**

Cache:

- last token IDs
- last raw decoded text

If token IDs are identical:

- return cached text immediately

### Task 4.2: Reduce timestamp recomputation

**Files:**

- Modify: `StreamingInferenceEngine.java`

- [ ] **Step 1: Recompute timestamps only when token list or time horizon changed materially**

Current timestamp construction walks every token every time.

Optimize by:

- reusing timestamps when token IDs and timestep count are unchanged
- only rebuilding when partial actually advanced

---

## Verification plan on emulator

### Required commands

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
```

### Required evidence

- [ ] Unit test proving partial-before-final ViewModel behavior
- [ ] Instrumentation test proving `runSample()` emits non-empty partials
- [ ] UI smoke proving `tv_realtime` becomes non-empty before `tv_final`
- [ ] Timing evidence showing fewer partial decode calls and lower cost per useful partial

### Nice-to-have evidence

- [ ] Debug log snapshot with:
  - partial call count
  - partial emit count
  - full rebuild fallback count
  - average `decodePartial()` duration

---

## Why this emulator work still matters for NPU devices

This optimization should benefit Snapdragon NPU devices too because it attacks shared overhead above the backend:

- Java buffering
- feature materialization
- encoder invocation policy
- beam-step scheduling
- partial-event gating

So if we make `decodePartial()` truly incremental on emulator, the same logic should reduce user-visible latency on QNN devices as well.

What emulator cannot prove:

- HTP provider initialization
- QNN-specific operator placement
- vendor-library performance characteristics

Practical reading:

- emulator is enough to optimize and verify the algorithmic/UI contract
- a later real-device rerun is still needed if we want to claim new NPU latency numbers

---

## Final exit checklist

- [ ] current `decodePartial()` cost is measured
- [ ] full-segment re-encode/re-decode path is removed from normal partial ticks
- [ ] sample mode has bounded partial scheduling again
- [ ] raw partial transcript is visible on emulator
- [ ] final transcript remains correct
- [ ] no regression to long sample completion
- [ ] new tests and timing evidence are committed
