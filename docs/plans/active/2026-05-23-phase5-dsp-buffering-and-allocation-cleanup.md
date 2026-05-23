# Phase 5 DSP, Buffering, And Allocation Cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reduce Java-side copy/allocation churn in the stable `enablePhase4=false` baseline so partial latency improves without relying on queue coalescing or model changes.

**Architecture:** Phase 4 proved that pipeline decoupling is useful observability groundwork, but it is not the current default because the offline sample benchmark regressed versus Phase 3. Phase 5 therefore returns to the stable synchronous path and attacks the next hottest non-model costs directly: boxed sample buffering in `StreamingInferenceEngine`, per-extract scratch allocation in `LogMelFeatureExtractor`, and unnecessary short-lived array churn around live audio ingestion. The phase is intentionally split so we can attribute gains to each memory/copy reduction instead of landing one giant refactor.

**Tech Stack:** Android Java, ONNX Runtime Android, JUnit4, Android instrumentation, ADB, PowerShell benchmark helpers, emulator-based QA.

---

## Why Phase 5 Exists

Current default baseline after disabling Phase 4:

```json
"inference": {
  "enablePhase1": false,
  "enablePhase2": true,
  "enablePhase3": true,
  "enablePhase4": false
}
```

Phase 4 taught us three important things:

- backlog/coalescing can be controlled, but it did not beat Phase 3 on the offline sample harness
- the most stable path today is still the synchronous Phase 3 baseline
- the next work should attack cost per partial call, not scheduling complexity first

The current code still has obvious Java churn:

- `StreamingInferenceEngine.acceptAudioChunk()` stores samples in `List<Short>` and does front-removal shifting
- every feature extract call allocates `floatSamples`, `powerSpectrum`, and `melEnergies`
- `MicrophoneCapturer` allocates a fresh `short[]` for every delivered frame

That means Phase 5 should prioritize:

- primitive buffering for segment audio accumulation
- scratch-buffer reuse inside feature extraction
- measurement for copy/allocation-sensitive parts of the pipeline

These items stay out of scope for Phase 5:

- new model exports or quantization
- QNN provider tuning
- punctuation redesign
- Phase 4 concurrency experiments

## Scope Lock

Phase 5 must not:

- re-enable Phase 4 by default
- change beam policy defaults from Phase 3
- alter ASR model artifacts
- change punctuation placement or final-result semantics

Phase 5 is complete only when:

- the default config remains `enablePhase4=false`
- buffer/DSP refactors preserve feature parity and transcript behavior
- benchmark metrics compare against a fresh Phase 5 baseline captured with Phase 4 disabled

## Starting Point

Reference artifacts:

- Phase 3 benchmark: `artifacts/perf/20260523-phase3-first-partial-policy-193548/summary.json`
- Phase 4 report: `docs/improvement-process/phase4-2026-05-23-pipeline-decoupling-and-partial-coalescing.md`

Expected toggles before starting:

```json
"inference": {
  "enablePhase1": false,
  "enablePhase2": true,
  "enablePhase3": true,
  "enablePhase4": false
}
```

## Files And Responsibilities

### Runtime / buffering

- Create: `app/src/main/java/com/navis/bkacs/asr/audio/ShortRingBuffer.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/MicrophoneCapturer.java`

### DSP / feature extraction

- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractor.java`

### Tests

- Create: `app/src/test/java/com/navis/bkacs/asr/audio/ShortRingBufferTest.java`
- Create: `app/src/test/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractorParityTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceJavaTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/perf/StreamingPerfTrackerTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

### Benchmark / reporting

- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create after baseline capture: `docs/improvement-process/phase5-baseline-<date>-phase4off.md`
- Create after completion: `docs/improvement-process/phase5-<date>-dsp-buffering-and-allocation-cleanup.md`

---

## Task 0: Freeze The Real Phase 5 Baseline

**Purpose:** Do not compare Phase 5 against a moving target. Capture a fresh baseline with `enablePhase4=false`.

**Files:**

- Modify: `app/src/main/baseassets/asr_config.json`
- Create after completion: `docs/improvement-process/phase5-baseline-<date>-phase4off.md`

- [ ] **Step 1: Confirm config toggles**

Verify `app/src/main/baseassets/asr_config.json` contains:

```json
"enablePhase1": false,
"enablePhase2": true,
"enablePhase3": true,
"enablePhase4": false
```

- [ ] **Step 2: Build and run the stable baseline**

Run:

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase5-baseline-phase4off
```

- [ ] **Step 3: Record the baseline summary**

Capture at least:

- `ttfpMs`
- `firstPartialTotalMs`
- `partialTotalMsP95`
- `finalMs`
- `featureMaterializeMsTotal`
- `encoderRunMsTotal`
- `decodeLoopMsTotal`
- `postProcessMsTotal`

Expected:

- the resulting benchmark artifact becomes the official Phase 5 comparison point

---

## Task 1: Replace Boxed Segment Audio Buffering

**Purpose:** Remove `List<Short>` boxing and front-removal shifting from `StreamingInferenceEngine.acceptAudioChunk()`.

**Files:**

- Create: `app/src/main/java/com/navis/bkacs/asr/audio/ShortRingBuffer.java`
- Create: `app/src/test/java/com/navis/bkacs/asr/audio/ShortRingBufferTest.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceJavaTest.java`

- [ ] **Step 1: Write the failing buffer tests**

Cover:

- append / size / clear
- reading out a fixed chunk without shifting the whole backing array
- wraparound behavior after partial drains

- [ ] **Step 2: Run the targeted tests to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.audio.ShortRingBufferTest" --tests "com.navis.bkacs.asr.model.StreamingInferenceJavaTest" --no-daemon
```

Expected:

- failure because the primitive buffer does not exist yet

- [ ] **Step 3: Implement `ShortRingBuffer` with chunk-drain support**

Contract:

- no boxing
- no `subList(...).clear()`
- chunk drain copies only the exact output window requested

- [ ] **Step 4: Replace `sampleBuffer` in `StreamingInferenceEngine`**

Rules:

- `acceptAudioChunk()` uses ring-buffer append
- fixed-size feature chunk extraction drains exactly `FEATURE_CHUNK_FRAMES * SAMPLES_PER_FEATURE_FRAME`
- finalization path can snapshot remaining samples without rebuilding from boxed entries

- [ ] **Step 5: Re-run the targeted tests to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.audio.ShortRingBufferTest" --tests "com.navis.bkacs.asr.model.StreamingInferenceJavaTest" --no-daemon
```

**Task 1 success gate:**

- `ShortRingBufferTest` green
- no transcript regression in `StreamingInferenceJavaTest`
- later benchmark should show lower per-partial CPU overhead than the Phase 5 baseline

---

## Task 2: Reuse DSP Scratch Buffers In `LogMelFeatureExtractor`

**Purpose:** Stop allocating large temporary arrays for every feature extract call.

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractor.java`
- Create: `app/src/test/java/com/navis/bkacs/asr/audio/LogMelFeatureExtractorParityTest.java`

- [ ] **Step 1: Write the failing parity tests**

Cover:

- same input samples -> same frame count
- same input samples -> numerically equivalent log-mel output within a tight tolerance
- reset behavior still clears history correctly

- [ ] **Step 2: Run the targeted tests to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.audio.LogMelFeatureExtractorParityTest" --no-daemon
```

Expected:

- failure because the parity test and/or scratch-path hooks do not exist yet

- [ ] **Step 3: Refactor to reusable scratch**

Recommended scratch objects:

- reusable `float[]` for PCM normalization
- reusable `float[]` for power spectrum
- reusable `float[]` for mel energies

Rules:

- keep `fftBuffer`, `fftAmplitudes`, and previous-sample semantics unchanged
- do not pool the returned `float[][] features`; only pool internal scratch

- [ ] **Step 4: Re-run the parity tests to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.audio.LogMelFeatureExtractorParityTest" --no-daemon
```

**Task 2 success gate:**

- parity tests green
- no measurable feature drift beyond the chosen tolerance

---

## Task 3: Make Live Audio Frame Delivery Less Allocation-Heavy

**Purpose:** Reduce avoidable per-frame allocations in the microphone path without introducing unsafe array reuse.

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/audio/MicrophoneCapturer.java`
- Modify: `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceJavaTest.java`

- [ ] **Step 1: Define the safety rule explicitly**

Do **not** reuse the same mutable `short[]` across frames once it is handed to `AudioFrame`.

- [ ] **Step 2: Minimize copies only where safe**

Allowed ideas:

- avoid allocating a second array when `read == chunk.length` by swapping between two owned capture buffers and copying only when needed
- isolate exact-size copy behavior to short reads only

Disallowed ideas:

- sharing one mutable array across multiple queued frames

- [ ] **Step 3: Add or extend tests around frame ownership**

Use a deterministic fake/driver helper if needed.

- [ ] **Step 4: Re-run focused tests**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.model.StreamingInferenceJavaTest" --no-daemon
```

**Task 3 success gate:**

- no frame-mutation regression
- live-path allocation count is reduced in later profiling

---

## Task 4: Add Phase 5-Specific Copy/Allocation Observability

**Purpose:** Expose the work Phase 5 is supposed to reduce, rather than inferring it indirectly from final latency.

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfTracker.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/perf/StreamingPerfSnapshot.java`
- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`

- [ ] **Step 1: Write the failing tests**

Add counters for at least:

- `audioChunkCopyMsTotal`
- `featureExtractMsTotal`
- `featureExtractCallCount`

- [ ] **Step 2: Run the targeted tests to verify RED**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

- [ ] **Step 3: Thread the counters into runtime**

Rules:

- capture only Phase 5-relevant copy/extract work
- avoid double-counting with existing `featureMaterializeMsTotal`

- [ ] **Step 4: Surface the counters in benchmark summaries**

Add aggregate rows and per-run columns.

- [ ] **Step 5: Re-run the targeted tests to verify GREEN**

Run:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.perf.StreamingPerfTrackerTest" --no-daemon
```

**Task 4 success gate:**

- new counters appear in `summary.json`
- instrumentation asserts they are non-negative and present

---

## Task 5: Full Verification, Benchmark, And Report

**Files:**

- Modify: `tools/perf/summarize-android-realtime-benchmark.ps1`
- Create after completion: `docs/improvement-process/phase5-<date>-dsp-buffering-and-allocation-cleanup.md`

- [ ] **Step 1: Run the full local verification**

```powershell
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest :app:testCpuCompatDebugUnitTest --no-daemon
```

- [ ] **Step 2: Install and run emulator instrumentation**

```powershell
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r 'D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk'
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

- [ ] **Step 3: Run the benchmark harness**

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Serial emulator-5554 -RunCount 3 -SkipBuild -SessionLabel phase5-dsp-buffering
```

- [ ] **Step 4: Capture allocation-sensitive evidence**

At minimum, collect:

- benchmark summary
- GC / allocation hints from logcat during the run
- optional `dumpsys meminfo` snapshots before/after if the run remains stable

- [ ] **Step 5: Write the improvement report**

Include:

- exact commands run
- final code path chosen
- metric deltas vs the fresh Phase 5 baseline from Task 0
- any tradeoff between `TTFP`, `partialTotalMsP95`, and `finalMs`

## Phase 5 Success Gate

Compared with the fresh `phase5-baseline-phase4off` benchmark from Task 0:

- `FEATURE_EXTRACT_MS_TOTAL_MEDIAN` drops by at least `20%`
- `AUDIO_CHUNK_COPY_MS_TOTAL_MEDIAN` drops by at least `25%`
- `FIRST_PARTIAL_TOTAL_MS_MEDIAN` drops by at least `10%`
- `PARTIAL_TOTAL_MS_P95_MEDIAN` drops by at least `15%`
- `FINAL_MS_MEDIAN` does not regress by more than `5%`
- `MEANINGFUL_PARTIAL_COUNT_MEDIAN` does not regress
- unit parity tests remain green

## Allowed Regression Band

- `DECODER_SESSION_RUNS_MEDIAN` may stay flat; Phase 5 is not a decoder-policy phase
- `PARTIAL_RESUME_COUNT_MEDIAN` may stay flat; Phase 5 is not a Phase 2 logic phase

## Expected Outcome

After this phase, the shared CPU path should be cheaper in a way that Phase 4 could not deliver alone:

- less boxed allocation
- fewer avoidable copies
- more stable partial timing on the stable synchronous path

At that point we can decide whether to:

- retry Phase 4 scheduling with a cheaper per-partial workload
- or move straight into model/runtime experiments with a much cleaner CPU baseline
