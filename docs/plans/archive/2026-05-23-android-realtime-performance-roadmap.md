# Android Realtime Performance Roadmap Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn BKMeeting from a "baseline works" Android ASR app into a measurably realtime app by reducing time-to-first-partial, partial update cost, and end-to-end sample/live latency without regressing transcript quality or the current official QNN lane.

**Architecture:** Treat performance work as two coordinated tracks. Track A optimizes the shared app path that exists on both emulator and Snapdragon devices: feature extraction, encoder/decode scheduling, partial emission policy, pipeline concurrency, and punctuation placement. Track B prepares model/runtime experiments such as quantization and QNN provider sweeps, but only claims real NPU gains after Track A is already green and a Snapdragon device is available again.

**Tech Stack:** Android Java, ONNX Runtime Android, Qualcomm QNN EP, Qualcomm AI Hub Workbench artifacts, Gradle, Android instrumentation, ADB, PowerShell benchmark helpers, emulator-based QA.

---

## How To Read This Plan

- Phases `0` through `5` are **emulator-safe** and should improve both CPU/emulator UX and Snapdragon/NPU UX because they remove shared overhead above the backend.
- Phase `6` is **experiment-prep only** until a Snapdragon device is available again. It can produce package-size, session-load, and correctness data on host/emulator, but it cannot honestly claim NPU speedup by itself.
- Every phase has:
  - a narrow goal
  - an explicit file list
  - exact benchmark commands
  - a success gate stated relative to the previous baseline

## Non-Negotiable Outcome Metrics

The plan is complete only when all of these are true:

- `TTFP_MS` (time-to-first-partial) is materially lower than today's baseline.
- `PARTIAL_P95_MS` (p95 time between meaningful partial UI updates) is materially lower than today's baseline.
- `FINAL_MS` (start or sample-trigger to final punctuated text) is lower or unchanged within the allowed regression band for each phase.
- `MEANINGFUL_PARTIAL_COUNT` is non-zero and does not regress to "only final text".
- `CUMULATIVE_ENCODER_FRAMES_PER_RUN` and `CUMULATIVE_DECODE_STEPS_PER_RUN` go down phase by phase until the major shared-path waste is removed.
- `STRICT_QNN` readiness is not regressed by any shared-path change.

Canonical metric definitions and maintained benchmark entrypoints now live in:

- `docs/architecture/testing.md`
- `docs/plans/archive/2026-05-23-android-realtime-benchmark-protocol.md`

## Emulator vs Snapdragon: What Gets Solved Where

### What emulator work solves for both emulator and Snapdragon

These items are backend-agnostic shared costs and therefore worth fixing now even without cloud NPU access:

- incorrect use of padded encoder output length
- full-segment recompute in `decodePartial()`
- over-aggressive beam-search cost in partial mode
- feature-buffer materialization and boxed audio buffering
- single-worker pipeline blocking
- punctuation placement in the critical path

If we reduce those costs on emulator, the same code path will also be cheaper on Snapdragon because QNN only accelerates part of the pipeline; the app still pays Java scheduling, CPU decoder/joiner cost, and UI/event cost.

### What emulator work does not solve by itself

These require a Snapdragon device later:

- true HTP latency numbers
- QNN provider-option sweeps such as `vtcm_mb` and `enable_htp_shared_memory_allocator`
- precompiled-vs-retained HTP runtime comparisons
- thermal and sustained-performance behavior

That is why this roadmap ends with a device-deferred phase instead of pretending emulator results are enough for all claims.

## Current Technical Hypotheses To Prove Or Kill

The current highest-value hypotheses are:

1. `BeamSearchTransducerDecoder` is decoding padded timesteps because it does not currently use the encoder output length tensor even though `OnnxModelInspector` discovers it.
2. `ZipformerEncoderInputPreparer` pads encoder input to `2009` frames for the precompiled encoder, so partial mode may be paying a far larger encoder cost than the user-visible audio requires.
3. `StreamingInferenceEngine.decodePartial()` is still effectively "re-run the segment" instead of "append only new work".
4. Partial mode is paying beam-search quality cost (`beam=5`) where the product value only requires fast, plausible, incremental UI text.
5. The single-threaded orchestrator currently serializes ingest, decode, and postprocess in a way that hides any backend gains.

The phase order below exists specifically to test those hypotheses in descending likely impact.

## Planned Files And Responsibilities

These are the primary files the roadmap expects to touch.

### Shared app hot path

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/ZipformerEncoderInputPreparer.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractor.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/MicrophoneCapturer.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`

### Runtime and session tuning

- Modify: `app/src/main/java/com/navis/bkacs/runtime/QnnProviderOptions.java`
- Modify: `app/src/main/java/com/navis/bkacs/runtime/OrtSessionOptionsFactory.java`
- Modify: `app/src/main/baseassets/asr_config.json`

### Tests and evidence

- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/SampleFlowInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Create: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`
- Create: `tools/perf/run-android-realtime-benchmark.ps1`
- Create: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create: `artifacts/perf/README.md`

### Optional model/runtime experiment files

- Modify: `python-model-test/On_device_Ai_option1_pilots.ipynb`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/bundle_manifest.json`
- Create: `docs/qnn/realtime-experiment-matrix.md`

---

## Phase 0: Measurement Harness And Reproducible Baseline

**Purpose:** Freeze a fair, repeatable baseline before touching any hot-path logic.

**Why this phase matters:** If we do not lock metrics now, every later "it feels faster" discussion will be hand-wavy and unreliable.

Detailed execution plan:

- `docs/plans/archive/2026-05-23-phase0-realtime-benchmark-baseline.md`

### Phase 0 Deliverables

- benchmark protocol doc checked in
- emulator-safe benchmark script checked in
- instrumentation path exposes the metrics defined in the protocol
- one baseline artifact folder for the current build

### Task 0.1: Add perf counters at the real hot boundaries

**Files:**
- Create: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`

- [ ] **Step 1: Add decode-stage timers**

Record at minimum:

- `feature_materialize_ms`
- `encoder_run_ms`
- `decode_loop_ms`
- `token_decode_ms`
- `timestamp_ms`
- `postprocess_ms`
- `partial_total_ms`
- `final_total_ms`

- [ ] **Step 2: Add work-volume counters**

Record at minimum:

- `feature_frames_seen`
- `feature_frames_encoded_this_call`
- `encoder_output_valid_steps`
- `decode_steps_executed_this_call`
- `decoder_session_runs`
- `joiner_session_runs`
- `meaningful_partial_emits`
- `duplicate_partial_suppressed`

- [ ] **Step 3: Add run-level snapshot export**

Expose the snapshot in a way instrumentation can collect, either by:

- logcat JSON line
- in-memory accessor used by tests
- or debug-only file artifact under app external files

### Task 0.2: Build a reproducible benchmark harness

**Files:**
- Create: `tools/perf/run-android-realtime-benchmark.ps1`
- Create: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create: `artifacts/perf/README.md`

- [ ] **Step 1: Script the baseline run**

The script must:

- build/install `cpuCompatDebug`
- clear logcat
- launch `com.navis.bkacs/.MainActivity`
- trigger `TEST SAMPLE`
- wait for `STOPPED`
- collect:
  - UI dumps
  - screenshots
  - logcat
  - perf snapshot lines

- [ ] **Step 2: Script N-run aggregation**

Run each benchmark `5` times and report:

- median
- p95
- min/max
- delta vs previous artifact folder

### Task 0.3: Lock baseline tests

**Files:**
- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/SampleFlowInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`

- [ ] **Step 1: Add a benchmark contract test**

The test should assert only structure, not speed:

- partial appears before final
- metrics snapshot exists
- decode/final counters are non-negative and internally consistent

- [ ] **Step 2: Capture the first baseline**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5
```

**Phase 0 success gate:**

- benchmark harness is green
- `artifacts/perf/<date>-phase0-baseline/summary.md` exists
- later phases must compare against this snapshot

**Improvement expectation vs previous phase:** none. This phase creates the baseline.

---

## Phase 1: Consume Real Encoder Output Length And Stop Decoding Padded Tail

**Purpose:** Remove the highest-probability waste first: decoding padded timesteps that are not real speech content.

### Task 1.1: Thread encoder output length through the decoder

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/OnnxModelInspector.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`

- [ ] **Step 1: Read the encoder length output tensor**

Update `encodeFeatures(...)` so it consumes both:

- encoder output frames
- encoder output valid length

- [ ] **Step 2: Set `encoderOutputLen` from the runtime value**

Do not derive it from fixed output shape alone when a real output-length tensor is present.

- [ ] **Step 3: Add tests for fixed-shape padded output**

Add tests with mocked encoder outputs proving that:

- padded tail frames are not decoded
- valid length smaller than fixed shape reduces decode steps

### Task 1.2: Prove the padded-tail hypothesis with metrics

**Files:**
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`

- [ ] **Step 1: Report `avg_valid_steps_per_partial` and `avg_decode_steps_per_partial`**
- [ ] **Step 2: Compare against Phase 0**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5 -Label phase1-valid-lens
```

**Phase 1 success gate:**

- `avg_decode_steps_per_partial` drops by at least `30%` vs Phase 0
- `TTFP_MS_MEDIAN` drops by at least `15%` vs Phase 0
- transcript output stays functionally identical on fixture tests

**Allowed regression band:**

- `FINAL_MS_MEDIAN` may regress by at most `5%`

---

## Phase 2: Make `decodePartial()` Truly Incremental

**Purpose:** Stop recomputing the whole segment for every partial.

Detailed execution plan:

- `docs/plans/archive/2026-05-23-phase2-incremental-partial-decode.md`

### Task 2.1: Split full rebuild from incremental append

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Create: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferencePerfContractTest.java`

- [ ] **Step 1: Add explicit progress markers**

At minimum:

- `encodedFeatureCount`
- `decodedTimeStep`
- `lastPartialTokenIds`
- `lastPartialText`

- [ ] **Step 2: Add an append-only path**

The decoder API should distinguish:

- cold start / rebuild
- append new encoder work

- [ ] **Step 3: Keep beam state across partials**

`decodePartial()` should not reset beams or timestep unless:

- segment reset
- hard fallback
- test-only forced rebuild

### Task 2.2: Remove full feature-array materialization on the normal path

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`

- [ ] **Step 1: Stop calling `featureBuffer.toArray(...)` on every partial**
- [ ] **Step 2: Keep a fallback rebuild path only for correctness recovery**

### Task 2.3: Measure cumulative work reduction

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5 -Label phase2-incremental-partial
```

**Phase 2 success gate:**

- `CUMULATIVE_ENCODER_FRAMES_PER_RUN` drops by at least `50%` vs Phase 1
- `CUMULATIVE_DECODE_STEPS_PER_RUN` drops by at least `50%` vs Phase 1
- `PARTIAL_TOTAL_MS_MEDIAN` drops by at least `35%` vs Phase 1
- `MEANINGFUL_PARTIAL_COUNT` does not go down

**Allowed regression band:**

- `FINAL_MS_MEDIAN` may regress by at most `5%`

---

## Phase 3: Split Partial Policy From Final Quality Policy

**Purpose:** Spend quality budget only where the product actually needs it.

Detailed execution plan:

- `docs/plans/archive/2026-05-23-phase3-first-partial-and-partial-policy.md`

Phase 2 changed the emphasis for this phase:

- tail re-decode waste is already down sharply
- `TTFP` and first-partial cost are now the most important gaps
- `decoderSessionRuns` are still high enough that suffix-cache reuse belongs in Phase 3
- punctuation/final-path redesign stays out of scope for this phase

### Task 3.1: Introduce separate decode modes for partial and final

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Modify: `app/src/main/baseassets/asr_config.json`

- [ ] **Step 1: Make partial decode configurable**

Planned knobs:

- `partialBeamSize`
- `finalBeamSize`
- optional `partialDecodeMode` with `GREEDY` or `BEAM`

- [ ] **Step 2: Default partial mode to the cheaper path**

The first candidate should be:

- partial `beam=1`
- final `beam=5`

- [ ] **Step 3: Add accuracy guards**

Fixture tests must prove:

- final transcript quality does not regress unexpectedly
- partial transcript remains readable enough for UX

### Task 3.2: Cache CPU-side decoder/joiner work where the suffix repeats

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`

- [ ] **Step 1: Cache decoder output by token suffix**
- [ ] **Step 2: Avoid rebuilding tensors when suffix is unchanged**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5 -Label phase3-partial-policy
```

**Phase 3 success gate:**

- `TTFP_MS_MEDIAN` drops by at least `20%` vs Phase 2
- `PARTIAL_P95_MS` drops by at least `25%` vs Phase 2
- fixture final-text checks stay green

**Allowed regression band:**

- `FINAL_MS_MEDIAN` may regress by at most `8%` if final quality is preserved

---

## Phase 4: Unblock Ingest With Pipeline Decoupling And Partial Coalescing

**Purpose:** Prevent slow partial work from stalling frame ingest and UI event freshness.

### Task 4.1: Separate ingest from decode

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/MicrophoneCapturer.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`

- [ ] **Step 1: Split the worker responsibilities**

Target structure:

- ingest queue / VAD path
- decode executor
- finalization path

- [ ] **Step 2: Coalesce stale partial jobs**

If a newer partial request arrives while an older one is pending:

- keep newest
- drop obsolete pending work

### Task 4.2: Instrument queue health

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`

- [ ] **Step 1: Track queue depth, drops, and decode backlog**
- [ ] **Step 2: Add a live-ish stress test using injected frames**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5 -Label phase4-pipeline
```

**Phase 4 success gate:**

- `QUEUE_DEPTH_P95 <= 4`
- `DROPPED_FRAME_COUNT = 0` for the reproducible harness
- `PARTIAL_P95_MS` drops by at least `15%` vs Phase 3
- no ordering regression in partial-before-final UI tests

---

## Phase 5: Reduce DSP, Buffering, And Allocation Churn

**Purpose:** Remove remaining Java-side overhead once the algorithmic waste is gone.

Detailed execution plan: `docs/plans/archive/2026-05-23-phase5-dsp-buffering-and-allocation-cleanup.md`

### Task 5.1: Replace boxed audio buffering

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/MicrophoneCapturer.java`

- [ ] **Step 1: Replace `List<Short>` with a primitive buffer**
- [ ] **Step 2: Avoid front-removal shifting and extra copies**

### Task 5.2: Reuse DSP buffers in `LogMelFeatureExtractor`

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractor.java`

- [ ] **Step 1: Reuse `floatSamples`, `powerSpectrum`, and `melEnergies` where safe**
- [ ] **Step 2: Add tests for feature parity before/after refactor**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5 -Label phase5-dsp-alloc
```

**Phase 5 success gate:**

- `FEATURE_EXTRACT_MS_MEDIAN` drops by at least `20%` vs Phase 4
- total allocations or GC events during the benchmark drop by at least `25%` vs Phase 4
- no feature-parity regression in unit tests

---

## Phase 6: Final Path And Punctuation Promotion

Detailed execution plan:

- `docs/plans/archive/2026-05-24-phase6-final-path-and-punctuation-promotion.md`

**Purpose:** Attack the biggest remaining user-visible delay after Phases 2-5 by making raw final text visible earlier, then promoting punctuated final text asynchronously.

**Important:** this phase stays emulator-safe and targets shared app logic, so its wins should carry over to Snapdragon/NPU devices too.

- This phase does **not** change model artifacts, quantization recipes, or QNN provider packaging.
- Quantization and artifact regeneration are intentionally deferred to the next phase so app-contract changes and model changes can be measured independently.

### Phase 6A: Host/Emulator-safe final-path split

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- Modify: `app/src/main/java/com/navis/bkacs/MainActivity.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`

- [ ] **Step 1: Publish raw final before punctuation**

- [ ] **Step 2: Move punctuation promotion off the critical path**

- [ ] **Step 3: Add explicit final-path metrics**

**Phase 6A success gate:**

- `rawFinalVisibleMs` materially beats the old punctuated-only final latency
- `ttfpMs` and partial UX do not regress materially
- punctuated final remains correct

### Phase 6B: Async punctuation optimization

Runs after `Phase 6A` is green.

- [ ] **Step 1: Add punctuation short-circuits and no-op suppression**
- [ ] **Step 2: Benchmark raw-final vs punctuated-final visibility**
- [ ] **Step 3: Keep promoted final correctness green**

**Phase 6B success gate:**

- `punctuationPromotionMs` drops materially vs `Phase 6A`
- promoted final text stays correct
- raw-final and punctuated-final ordering stays stable in user QA

---

## Phase 7: Quantization And Artifact Refresh

Detailed phase record:

- `docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`

**Purpose:** Regenerate model artifacts after the app-side final-path contract is stable, using stronger quantization experiments and broader artifact coverage to reduce runtime cost on both CPU fallback and Snapdragon/QNN lanes.

**Important:** this phase is where model changes happen. It is intentionally separated from `Phase 6` so we can attribute wins or regressions either to app logic or to model artifacts.

### Phase 7A: Host/Emulator-safe artifact experiment prep

**Files:**
- Modify: `python-model-test/On_device_Ai_option1_pilots.ipynb`
- Create: `docs/qnn/realtime-experiment-matrix.md`
- Modify: `modelassets/src/main/assets/models/asr/zipformer/*/bundle_manifest.json`
- Modify: `modelassets/src/main/assets/models/punctuation/vpcd/*/bundle_manifest.json`

- [ ] **Step 1: Define the quantization experiment matrix**

Track at minimum:

- `Zipformer encoder-only precompiled` vs `encoder+decoder+joiner` experiment lanes
- stronger decoder/joiner quantization candidates for Zipformer
- deeper layer quantization candidates for VPCD
- retained vs precompiled artifact refresh
- package size, session creation time, final correctness, and emulator latency deltas

- [ ] **Step 2: Regenerate candidate artifacts without changing the shipping lane yet**

- [ ] **Step 3: Compare candidates on emulator-safe metrics**

Allowed claims:

- package/bundle size
- session creation time
- correctness on sample fixtures
- emulator CPU behavior

Not allowed claims:

- real NPU speedup without Snapdragon evidence

**Phase 7A success gate:**

- experiment matrix doc exists
- every candidate has an accept/reject rule
- at least one candidate lane is selected for device validation

### Phase 7B: Deferred Snapdragon/QNN validation

Blocked until device access returns.

- [ ] **Step 1: Re-run the benchmark protocol on `qnnOfficialArm64`**
- [ ] **Step 2: Compare retained/precompiled and quantized artifact sweeps**
- [ ] **Step 3: Evaluate QNN provider-option sweeps only after the winning artifacts are chosen**
- [ ] **Step 4: Promote only the winning artifact lane**

**Phase 7B success gate:**

- chosen quantized lane beats the previous Snapdragon baseline by the target amount defined in the experiment matrix
- strict QNN tests remain green

---

## Phase 8: VPCD Realtime Acceleration

Detailed phase record:

- `docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`

**Purpose:** After Phase 7 selected the best current artifact family, focus entirely on the remaining punctuation bottleneck. This phase is VPCD-first and aims to make punctuation fast enough for a genuinely realtime-feeling app path by combining smaller artifact shapes, stricter punctuation-only benchmarking, and bounded-runtime strategies.

### Phase 8A: Artifact shrink and punctuation-only benchmarking

- [ ] **Step 1: Freeze a punctuation-only baseline**
- [ ] **Step 2: Generate smaller-shape VPCD candidates**
- [ ] **Step 3: Run golden quality gates before Android benchmarking**
- [ ] **Step 4: Benchmark surviving artifact lanes in isolation**

**Phase 8A success gate:**

- at least one `GREEN` VPCD artifact lane beats the punctuation-only control by at least `35%`
- a primary and fallback artifact lane are selected

### Phase 8B: Runtime shrink and app-path promotion

- [ ] **Step 1: Add bounded runtime strategies for punctuation**
- [ ] **Step 2: Benchmark runtime lanes on the surviving artifact winner**
- [ ] **Step 3: Promote only the best app-level VPCD lane**

**Phase 8B success gate:**

- app-level `punctuationPromotionMs` drops by at least `50%` vs the current `Phase 6` control
- final text remains inside the `GREEN` or approved `YELLOW` quality envelope

---

## Phase 9: Optional Final-Latency Polish

**Purpose:** Only after partial UX is genuinely realtime and the winning VPCD lane is chosen, polish any remaining latency edge cases.

### Candidate work

- bounded decode length or early-stop heuristics not already absorbed into `Phase 8`
- UI polish for raw-final to promoted-final transition
- low-risk provider knobs or thread tuning that did not belong in earlier phases

**Rule:** Do not start Phase 9 until Phases `1` through `8` are green enough to establish the new default lane.

---

## Verification Commands Per Phase

These commands run after every implementation phase unless the task says otherwise:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5 -Label <phase-label>
```

Manual QA after every phase:

```powershell
adb -s emulator-5554 shell am start -n com.navis.bkacs/.MainActivity
adb -s emulator-5554 shell uiautomator dump /sdcard/ui-phase.xml
adb -s emulator-5554 shell input tap 540 580
```

Capture and keep:

- screenshot before tap
- screenshot mid partial
- screenshot final
- logcat
- benchmark summary markdown

---

## Final Exit Criteria

- [ ] Phase 0 benchmark harness exists and is stable.
- [ ] Phase 1 proves padded-tail decode waste was removed or disproves it with data.
- [ ] Phase 2 makes partial decode incremental by measurable counters.
- [ ] Phase 3 spends less compute on partial than final while preserving final quality.
- [ ] Phase 4 prevents decode work from blocking ingest freshness.
- [ ] Phase 5 reduces Java-side DSP/allocation overhead or is explicitly left disabled by evidence.
- [ ] Phase 6 splits raw final visibility from punctuated final promotion without regressing partial UX.
- [ ] Phase 7 defines and evaluates the quantization/artifact experiment matrix.
- [ ] Phase 7B is clearly blocked on device access instead of being faked with emulator claims.
- [ ] Phase 8 produces a faster primary and fallback VPCD lane with explicit golden-sample evidence.
- [ ] Every phase leaves behind a benchmark artifact folder with explicit deltas vs the previous phase.

---

## Completion Status

This roadmap is complete as a planning artifact. The implemented phases have been folded into maintained current-state docs and completed-phase evidence files.

## Canonical Docs Updated

- `docs/architecture/testing.md`
- `docs/improvement-process/phase1-2026-05-23-valid-output-length.md`
- `docs/improvement-process/phase2-2026-05-23-incremental-partial-decode.md`
- `docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md`
- `docs/improvement-process/phase4-2026-05-23-pipeline-decoupling-and-partial-coalescing.md`
- `docs/improvement-process/phase5-2026-05-23-dsp-buffering-and-allocation-cleanup.md`
- `docs/improvement-process/phase6-2026-05-24-final-path-and-punctuation-promotion.md`
- `docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`
- `docs/improvement-process/phase-stack-comparison-2026-05-24.md`

## Repository Update Notes

- The shared realtime benchmark workflow is now maintained through `tools/perf/run-android-realtime-benchmark.ps1`, `tools/perf/summarize-android-realtime-benchmark.ps1`, and `docs/architecture/testing.md`.
- The phase-by-phase implementation story, metrics, winners, and trade-offs now live in `docs/improvement-process/` as one file per completed phase.
- Current runtime and deployment guidance for the resulting Android/QNN lane lives under:
  - `docs/architecture/`
  - `docs/qnn/`
- Any new performance effort should start as a fresh dated plan in `docs/plans/active/` instead of reusing this completed roadmap in place.
