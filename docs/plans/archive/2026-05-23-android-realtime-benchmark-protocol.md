# Android Realtime Benchmark Protocol Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Define one canonical benchmark protocol for BKMeeting Android ASR so every performance phase can be compared against the previous one using the same flows, the same artifacts, and the same metric formulas.

**Architecture:** Use a reproducible emulator-first benchmark harness centered on `cpuCompatDebug` and `TEST SAMPLE`, because that gives stable, scriptable runs for shared-path work. Add a secondary injected-live benchmark for cadence and queue-health checks. Device/NPU runs plug into the same metric schema later, but are not required to execute the shared-path phases now.

**Tech Stack:** Android instrumentation, ADB, PowerShell, ONNX Runtime profiling hooks, emulator UI automation, repo-local artifact folders.

---

## Canonical Benchmark Principles

- Always compare **phase N** against the immediately previous accepted phase, not against memory or ad-hoc screenshots.
- Do not change more than one performance hypothesis at a time inside a phase.
- The benchmark harness should report both:
  - **latency**
  - **work volume**
- UI-only observations do not count as proof without counters or timing snapshots.
- Emulator numbers are noisy in absolute terms, so phase gates should use:
  - repeated runs (`5`)
  - median / p95
  - relative deltas

## Benchmark Flows

### Flow A: Reproducible sample flow

**Purpose:** Main scoring flow for nearly all shared-path phases.

Trigger:

- launch app
- tap `TEST SAMPLE`
- wait until state becomes `STOPPED`

Variant:

- `cpuCompatDebug`

Why this is the primary benchmark:

- deterministic input asset
- deterministic UI path
- easy adb automation
- stable enough for repeated runs

### Flow B: Injected live-style flow

**Purpose:** Validate queue health and partial cadence under a "live-ish" stream without relying on flaky emulator microphone input.

Trigger:

- instrumentation feeds frame chunks through the live pipeline path with wall-clock paced injection

Variant:

- `cpuCompatDebug`

Why this exists:

- some optimizations help sample flow but still starve true live cadence
- this catches queue backlog and stale-partial behavior

### Flow C: Manual UI proof

**Purpose:** Preserve user-facing proof after each accepted phase.

Trigger:

- manual or scripted `adb` launch
- tap `TEST SAMPLE`
- capture:
  - initial screenshot
  - mid-partial screenshot
  - final screenshot

This is not the primary performance gate, but it is required evidence.

---

## Canonical Metrics

Every benchmark summary must include all of the metrics below.

### UI-visible latency metrics

- `TTFP_MS`
  - definition: elapsed ms from `RUNNING` emission or sample trigger to the first non-empty partial UI event
- `PARTIAL_GAP_MS`
  - definition: elapsed ms between consecutive meaningful partial events
- `FINAL_MS`
  - definition: elapsed ms from trigger to final text emission
- `STOPPED_MS`
  - definition: elapsed ms from trigger to `STOPPED` state

### Work-volume metrics

- `FEATURE_FRAMES_SEEN`
  - total feature frames accumulated for the segment
- `ENCODER_FRAMES_THIS_CALL`
  - frames sent into the encoder for a single partial/final call
- `CUMULATIVE_ENCODER_FRAMES_PER_RUN`
  - sum of `ENCODER_FRAMES_THIS_CALL` across the whole run
- `VALID_ENCODER_STEPS_THIS_CALL`
  - valid output timesteps reported by encoder length output
- `DECODE_STEPS_THIS_CALL`
  - timesteps actually decoded in the beam loop for one call
- `CUMULATIVE_DECODE_STEPS_PER_RUN`
  - sum of decode steps across the whole run
- `DECODER_SESSION_RUNS`
  - number of decoder-session invocations
- `JOINER_SESSION_RUNS`
  - number of joiner-session invocations

### Event-quality metrics

- `MEANINGFUL_PARTIAL_COUNT`
  - number of partial events whose text is non-empty and different from the previous emitted partial
- `DUPLICATE_PARTIAL_SUPPRESSED`
  - count of partials skipped because text did not change
- `FINAL_TEXT_PRESENT`
  - boolean
- `LAST_ERROR_EMPTY`
  - boolean

### Pipeline-health metrics

- `QUEUE_DEPTH_MAX`
- `QUEUE_DEPTH_P95`
- `DROPPED_FRAME_COUNT`
- `PENDING_PARTIAL_JOB_COUNT_MAX`

### Allocation / DSP metrics

- `FEATURE_EXTRACT_MS`
- `GC_EVENT_COUNT`
- `ALLOC_BYTES_ESTIMATE`

These can be approximate if the first implementation cannot produce exact allocation bytes, but the approximation method must be documented.

---

## Artifact Layout

Every run produces one folder:

- `artifacts/perf/YYYYMMDD-phaseX-label-runNN/`

Every aggregated phase summary produces one folder:

- `artifacts/perf/YYYYMMDD-phaseX-label-summary/`

Each single-run folder must contain:

- `benchmark.json`
- `logcat.txt`
- `ui-initial.xml`
- `ui-mid.xml`
- `ui-final.xml`
- `initial.png`
- `mid.png`
- `final.png`

Each summary folder must contain:

- `summary.md`
- `summary.json`
- `delta-vs-previous.md`
- `raw-run-table.csv`

---

## Required Commands

### Build and test

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
```

### Benchmark run

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 `
  -Variant cpuCompatDebug `
  -Runs 5 `
  -Label phaseN-description
```

### Manual UI proof

```powershell
adb -s emulator-5554 shell am start -n com.navis.bkacs/.MainActivity
adb -s emulator-5554 shell uiautomator dump /sdcard/ui-now.xml
adb -s emulator-5554 shell input tap 540 580
```

---

## Statistical Rules

### Run count

- Minimum accepted run count per phase: `5`
- If relative standard deviation of `TTFP_MS` or `FINAL_MS` exceeds `15%`, rerun the phase or investigate flakiness before claiming a result.

### Reported values

Always report:

- median
- p95
- min
- max
- delta vs previous phase median
- delta vs Phase 0 median

### Phase acceptance rule

A phase is accepted only when:

- the target metric improves by at least the threshold written in the roadmap
- the "allowed regression band" metrics stay inside bounds
- correctness tests stay green

If the target metric improves but correctness regresses, the phase is rejected.

If correctness stays green but the metric gain is below threshold, the phase is inconclusive and must either:

- be iterated once more
- or be rejected in favor of the next hypothesis

---

## Baseline Comparison Table Template

Every `summary.md` should include a table like this:

| Metric | Phase 0 | Previous Phase | Current Phase | Delta vs Previous | Delta vs Phase 0 |
| --- | ---: | ---: | ---: | ---: | ---: |
| `TTFP_MS_MEDIAN` | x | y | z | `((z-y)/y)` | `((z-x)/x)` |
| `PARTIAL_P95_MS` | x | y | z | ... | ... |
| `FINAL_MS_MEDIAN` | x | y | z | ... | ... |
| `CUMULATIVE_ENCODER_FRAMES_PER_RUN` | x | y | z | ... | ... |
| `CUMULATIVE_DECODE_STEPS_PER_RUN` | x | y | z | ... | ... |
| `MEANINGFUL_PARTIAL_COUNT_MEDIAN` | x | y | z | ... | ... |
| `QUEUE_DEPTH_P95` | x | y | z | ... | ... |

---

## Metric Collection Responsibilities

### Engine layer

Owned by:

- `StreamingInferenceEngine`
- `BeamSearchTransducerDecoder`

Collects:

- encoder/decode timings
- work-volume counters
- token/timestamp cost

### Orchestrator layer

Owned by:

- `StreamingAsrOrchestrator`

Collects:

- event timestamps
- queue depth
- dropped frames
- partial suppression
- postprocess timings

### Harness layer

Owned by:

- `tools/perf/run-android-realtime-benchmark.ps1`
- instrumentation tests

Collects:

- app launch time markers
- UI dump timestamps
- adb artifacts
- N-run aggregation

---

## Emulator-Safe vs Device-Deferred Claims

### Claims allowed from emulator-only data

- shared app path got faster
- partial UI appears sooner
- duplicate work went down
- queue/backlog behavior improved
- DSP/allocation overhead improved
- final text correctness stayed stable

### Claims not allowed from emulator-only data

- QNN HTP got faster
- Snapdragon NPU throughput improved
- provider-option changes are beneficial on device
- thermal behavior improved

These must be reserved for the future Snapdragon rerun.

---

## Phase-Specific Evaluation Checklist

This checklist must be repeated after every roadmap phase.

- [ ] Build passes.
- [ ] Unit tests pass.
- [ ] Instrumentation tests pass.
- [ ] `5` benchmark runs completed.
- [ ] `summary.md` written.
- [ ] `delta-vs-previous.md` written.
- [ ] screenshots and UI dumps captured.
- [ ] phase success gate from the roadmap evaluated explicitly.
- [ ] if rejected, write why it was rejected before moving on.

---

## Final Exit Criteria For The Protocol

- [ ] One script can reproduce the sample benchmark from a clean emulator state.
- [ ] The script emits structured output that later phases can diff.
- [ ] The metric schema is stable enough that phases `1` through `5` can reuse it unchanged.
- [ ] The protocol explicitly distinguishes emulator-safe claims from device-only claims.

---

## Completion Status

This protocol has been implemented and its maintained current-state guidance now lives outside `docs/plans/active/`.

## Canonical Docs Updated

- `docs/architecture/testing.md`
- `docs/improvement-process/phase-stack-comparison-2026-05-24.md`

## Repository Update Notes

- The maintained benchmark entrypoint is now the realtime harness section in `docs/architecture/testing.md`.
- The repo contains the benchmark scripts this plan called for:
  - `tools/perf/run-android-realtime-benchmark.ps1`
  - `tools/perf/summarize-android-realtime-benchmark.ps1`
- The maintained emulator-safe benchmark contract is enforced through:
  - `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
  - `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Cross-phase benchmark outcomes are preserved under `docs/improvement-process/` rather than being kept as a live plan.
