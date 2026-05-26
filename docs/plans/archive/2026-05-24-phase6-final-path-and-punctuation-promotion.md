# Phase 6 Final Path And Punctuation Promotion Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep the strong `Phase 2 + Phase 3` partial UX, but make the user see a final result much sooner by splitting raw-final publication from punctuation completion and by reducing the cost of the final post-process path.

**Architecture:** `Phase 6` treats final delivery as a two-stage flow. Stage 1 publishes the raw final ASR result immediately when ASR finalization finishes. Stage 2 runs punctuation and casing promotion on a dedicated async path, then upgrades the displayed final text only if the punctuated output is meaningfully different. This phase does not change the NPU/runtime lane; it targets shared app logic that will benefit both emulator and Snapdragon devices.

**Tech Stack:** Android Java, existing `StreamingAsrOrchestrator` / `AsrViewModel` pipeline, ONNX Runtime punctuation model, emulator benchmark harness, Android instrumentation, ADB UI QA.

---

## Phase Boundary

`Phase 6` is an **app-contract phase**, not a **model-artifact phase**.

That means this phase may change:

- final event sequencing
- UI state transitions
- punctuation scheduling
- final-path observability

But this phase must **not** change:

- ASR or punctuation quantization recipes
- bundle manifests for new artifact families
- QNN provider packaging strategy
- model compile targets

Those belong to `Phase 7`, not here.

## Why Phase 6 Is Next

Current evidence says the next bottleneck is no longer the partial decode path:

- `phase2-phase3` is still the best pure-latency stack on emulator.
- `phase2-3-5` kept correctness but did not beat `phase2-phase3` on `ttfpMs` or `finalMs`.
- The remaining dominant cost is `postProcessMsTotal`, not DSP copy or decoder session count.

Reference evidence:

- [phase-stack-comparison-2026-05-24.md](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/improvement-process/phase-stack-comparison-2026-05-24.md)
- [phase3 report](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md)
- [phase5 report](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/improvement-process/phase5-2026-05-23-dsp-buffering-and-allocation-cleanup.md)

`Phase 6` therefore focuses on:

1. making raw final text visible earlier
2. moving punctuation off the critical path
3. measuring exactly how much of the remaining latency belongs to punctuation vs final ASR finalize

## User-Visible Contract To Preserve

This phase changes the final contract, so the UI behavior must be explicit.

Required behavior:

1. `tv_realtime` still shows partial text while decoding is active.
2. When ASR finalization finishes, the user sees a final text immediately, even if punctuation is not done yet.
3. If punctuation later improves the text, `tv_final` is promoted in place.
4. If punctuation is a no-op, the user must not see flicker or duplicate final transitions.
5. A stale promotion from an older run must never overwrite a newer run.

## Baseline For Comparison

Until Phase 6 proves otherwise, the reference baseline to beat is:

- `enablePhase1=false`
- `enablePhase2=true`
- `enablePhase3=true`
- `enablePhase4=false`
- `enablePhase5=false`

Use these artifacts as the comparison point:

- [phase2-phase3 benchmark summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260523-phase3-first-partial-policy-193548/summary.md)
- [phase235 user-flow validation](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/android-ui/20260524-phase235-config-check/ui-final.xml)

## Explicit Non-Goals

`Phase 6` is not trying to:

- reduce partial decode steps further
- redesign beam-search behavior
- reintroduce `Phase 4`-style pipeline decoupling experiments
- prove a new NPU lane
- claim any quantization win

If those topics come up during implementation, they should be recorded as `Phase 7` or `Phase 8` follow-ups instead of being folded into this phase.

## Success Metrics

Phase 6 must start publishing and comparing these final-path metrics:

- `rawFinalVisibleMs`
- `rawFinalTotalMs`
- `punctuationPromotionMs`
- `punctuatedFinalVisibleMs`
- `finalPromotionChangedText` count
- `finalPromotionNoopCount`

Phase 6 is successful only if all of these are true relative to the `phase2-phase3` baseline:

- `ttfpMs` median does not regress by more than `5%`
- `meaningfulPartialCount` does not regress
- `rawFinalVisibleMs` median is at least `40%` lower than current punctuated-only `finalMs`
- `punctuatedFinalVisibleMs` median is no worse than `10%` above the old `finalMs`
- `postProcessMsTotal` is either lower, or clearly moved off the user-visible critical path by the new two-stage UI contract
- user-flow QA shows raw final appears before punctuation promotion and the final promoted text remains correct

## Event Contract To Implement

Preferred event ordering for one successful sample run:

1. `StateChanged(INITIALIZED)`
2. `StateChanged(RUNNING)`
3. `PartialResult(...)` repeated zero or more times
4. `RawFinalResult(...)`
5. optional `FinalResult(...)` if punctuation materially changes the text
6. `StateChanged(STOPPED)`

If punctuation is a no-op:

- `RawFinalResult(...)` may be the only final-text event
- `FinalResult(...)` may be suppressed entirely, or emitted only if the implementation keeps it semantically distinct and test-protected

The plan must choose one of those two variants and lock it in tests.

## File Map

### Pipeline and final-path runtime

- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`

### Event and UI contract

- Modify: `app/src/main/java/com/navis/bkacs/asr/api/RecognitionEvent.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- Modify: `app/src/main/java/com/navis/bkacs/MainActivity.java`

### Config and policy

- Modify: `app/src/main/baseassets/asr_config.json`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`

### Tests and benchmark tooling

- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`
- Create or modify: `app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`

---

## Task 1: Add Final-Path Observability Before Changing Behavior

**Purpose:** Split final latency into named stages so later improvements can be attributed honestly.

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`

- [ ] **Step 1: Add final-stage metrics to the perf tracker**

Track at minimum:

- `rawFinalVisibleAtMs`
- `rawFinalTotalMs`
- `punctuationStartedAtMs`
- `punctuationPromotionMs`
- `punctuatedFinalVisibleAtMs`
- `finalPromotionChangedTextCount`
- `finalPromotionNoopCount`

- [ ] **Step 2: Publish the new metrics in the snapshot JSON**

The new fields must appear in `ASR_PERF` output and in benchmark summary markdown/json.

- [ ] **Step 3: Add instrumentation assertions**

Add test checks proving:

- the new fields are present
- durations are non-negative
- `punctuatedFinalVisibleAtMs >= rawFinalVisibleAtMs`

- [ ] **Step 4: Capture a fresh baseline with Phase 5 disabled**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase6-baseline-phase23
```

**Task 1 success gate:**

- benchmark summary contains all new final-path fields
- current final path is numerically split into raw-final time and punctuation-promotion time

---

## Task 2: Publish Raw Final Immediately And Promote Punctuated Final Later

**Purpose:** Give the user a usable final result as soon as ASR finalization completes instead of forcing them to wait for punctuation.

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/RecognitionEvent.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- Modify: `app/src/main/java/com/navis/bkacs/MainActivity.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

- [ ] **Step 1: Add a distinct event for raw final readiness**

Preferred contract:

- `RecognitionEvent.RawFinalResult`
- keep existing `RecognitionEvent.FinalResult` as the promoted punctuated final

- [ ] **Step 1.5: Decide the no-op promotion policy**

Pick one explicit rule and cover it in tests:

- suppress `FinalResult` when promoted text equals raw final text
- or still emit `FinalResult` but mark it as a no-op promotion internally

- [ ] **Step 2: Emit raw final before punctuation**

`StreamingAsrOrchestrator.flushFinalSegment()` should:

1. finalize ASR
2. emit `RawFinalResult`
3. dispatch punctuation promotion work
4. emit promoted `FinalResult` only after punctuation completes

- [ ] **Step 3: Update UI state to represent promotion in progress**

Add minimal state such as:

- `isFinalPromotionPending`
- `rawFinalText`

Contract:

- `tv_realtime` may clear after raw final is published
- `tv_final` should show raw final immediately
- when punctuation completes, `tv_final` is replaced with the promoted text
- if punctuation is a no-op, `tv_final` should remain stable with no user-visible flicker

- [ ] **Step 4: Add functional tests**

Tests must prove:

- raw final appears before punctuated final
- punctuated final eventually replaces raw final
- final state remains stable if punctuation output is identical to raw text

**Task 2 success gate:**

- user can see final text earlier than before
- `rawFinalVisibleMs` median is materially lower than old `finalMs`
- no regression in partial-before-final contract

---

## Task 3: Move Punctuation Promotion Onto A Dedicated Async Worker

**Purpose:** Keep punctuation from blocking segment completion, UI updates, or a new run.

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

- [ ] **Step 1: Add a dedicated punctuation executor**

Keep it isolated from:

- live frame ingest
- partial decode worker
- main engine executor

- [ ] **Step 2: Add promotion cancellation and run identity**

If a new run starts while punctuation for the previous run is still in flight:

- cancel or ignore stale promotion
- never let stale final text overwrite the new run's UI

- [ ] **Step 3: Track promotion backlog and stale-result suppression**

Add metrics for:

- max promotion backlog
- stale promotion suppressions
- promotion completions

**Task 3 success gate:**

- no stale final overwrite in tests
- punctuation work no longer blocks raw final publication
- benchmark shows stable or improved `ttfpMs`
- multiple back-to-back sample runs do not leak promotion from one run into the next

---

## Task 4: Reduce Punctuation Work Without Changing Final Text Contract

**Purpose:** After the async split is green, cut avoidable punctuation cost itself.

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Modify: `app/src/main/baseassets/asr_config.json`
- Create or modify: `app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java`

- [ ] **Step 1: Add cheap short-circuits**

Short-circuit punctuation when:

- normalized text is empty
- normalized text is unchanged from the last final promotion input
- output is identical to raw input

- [ ] **Step 2: Add explicit config for final-punctuation policy**

Candidate flags:

- `enablePhase6`
- `finalPromotionMode`
- `skipPunctuationWhenUnchanged`

Keep defaults conservative and reversible.

- [ ] **Step 3: Add correctness tests**

Tests must prove:

- punctuation short-circuits do not change the canonical sample final text unexpectedly
- fallback raw-final behavior still works if punctuation throws or returns empty

**Task 4 success gate:**

- `punctuationPromotionMs` median drops vs Task 2 baseline
- canonical final text stays stable on the sample fixture
- no-op promotion count is visible in the benchmark output

---

## Task 5: Re-benchmark And Re-QA Like A User

**Purpose:** Prove the new final contract works both in metrics and in actual UI behavior.

**Files:**
- Modify: `docs/improvement-process/phase6-2026-05-24-final-path-and-punctuation-promotion.md`
- Use existing artifact folders under `artifacts/perf/` and `artifacts/android-ui/`

- [ ] **Step 1: Run full verification**

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase6-final-path
```

- [ ] **Step 2: Run user-style UI QA**

Capture:

- UI dump before tap
- UI dump when raw final first appears
- UI dump after promoted punctuated final appears
- screenshots for the same three moments
- full `logcat`

- [ ] **Step 3: Write the improvement report**

The report must compare:

- Phase 3 baseline
- Phase 6 result

And it must answer explicitly:

- how much earlier raw final appears
- whether punctuated final stayed correct
- whether partial UX was preserved
- whether punctuation still changes enough outputs to justify staying enabled in the final path

**Task 5 success gate:**

- improvement report exists
- user-style emulator QA proves the two-stage final contract visually

---

## What Phase 6 Will Do Next

In plain language, the next implementation phase will:

1. measure exactly how much time is spent in final ASR vs punctuation
2. show raw final text immediately instead of waiting for punctuation
3. run punctuation in the background and upgrade the final text when ready
4. add guardrails so stale punctuation can never overwrite a newer run
5. only after that, trim punctuation work itself with safe short-circuits

This is the highest-value next step because it targets the biggest remaining user-visible delay while preserving the strongest wins already achieved by `Phase 2` and `Phase 3`.
