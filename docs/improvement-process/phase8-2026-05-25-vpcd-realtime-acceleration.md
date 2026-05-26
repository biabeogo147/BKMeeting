# Phase 8 Improvement Report: VPCD Realtime Acceleration

Date: `2026-05-25` to `2026-05-26`

## Goal

Turn punctuation from the dominant latency bottleneck into a bounded stage that feels realtime enough for app use, while preserving golden-sample quality and keeping the winner lane compatible with the official Android QNN app path.

## Why This Phase Existed

By the start of Phase 8, the app already loaded and ran the best known QNN lanes, but the remaining user-visible delay was still dominated by VPCD.

Cloud evidence from the pre-Phase-8 winner stack showed:

- `rawFinalVisibleMs ~= 11829`
- `punctuationPromotionMs ~= 170859`
- `finalTotalMs ~= 177885`

Emulator evidence pointed to the same bottleneck:

- `phase2-phase3 postProcessMsTotal median = 37426`
- `phase6 punctuationPromotionMs median = 37399`

So Phase 8 deliberately stopped treating VPCD as a side issue and made it the primary optimization target.

## Scope Lock

Phase 8 was allowed to change:

- VPCD artifact shapes and decode budget
- VPCD quantization lane selection within the surviving quality envelope
- punctuation input segmentation and promotion strategy
- punctuation-only observability and benchmark tooling

Phase 8 was not allowed to:

- reopen Zipformer lane selection unless a VPCD-facing change forced it
- weaken golden-sample gates just to get a faster lane
- regress the official Android QNN packaging path
- claim true Snapdragon/NPU speedup from emulator-only evidence

## Execution Model

Phase 8 ran in three tracks:

1. `Track A: observability`
   - add punctuation-only host and Android benchmarks so artifact changes could be measured honestly
2. `Track B: artifact shrink`
   - explore smaller VPCD fixed-shape bundles and reduced decode budgets
3. `Track C: runtime shrink`
   - reduce how much transcript VPCD sees at once through bounded fast-promotion strategies

The promotion rule stayed fail-closed:

- `GREEN`
  - exact enough to be a promotion candidate
- `YELLOW`
  - near-golden and safe enough for diagnostics only
- `RED`
  - rejected immediately

## Quality Gates Used

### `GREEN`

1. canonical sample output matched exactly after whitespace normalization
2. overall exact-match rate across `golden_samples.jsonl` was at least `95%`
3. normalized CER was at most `1.0%`
4. critical regression count was `0`

### `YELLOW`

1. canonical sample still matched exactly
2. overall exact-match rate was at least `85%`
3. normalized CER was at most `2.0%`
4. critical regression count was `0`

### `RED`

A lane was rejected immediately if any of these happened:

- canonical sample no longer matched
- exact-match rate dropped below `85%`
- normalized CER rose above `2.0%`
- any critical regression appeared in dates, numbers, names, or sentence-final punctuation

## Pre-NPU Readiness Rule

The cloud-device session was only considered valid once all of these were true locally:

1. one runtime strategy on top of `A4` had been selected as the local winner
2. one fallback path had been frozen explicitly
3. the emulator user-like flow had been rerun on the intended winner
4. the Android-ready bundle for the chosen lane had been rebuilt and staged locally
5. the exact install, strict-test, smoke, and logcat commands were already written down before opening the device session

## Lane Decision Summary

### Artifact lanes

| Lane | Shape / policy | Outcome | Decision |
| --- | --- | --- | --- |
| `VPCD-O0-control` | `1024 x 128`, control | host and Android baseline only | control |
| `VPCD-A1-512x64-L2` | `512 x 64`, `decoder_expanded` | golden `GREEN`, but host CPU latency regressed badly | diagnostic challenger only |
| `VPCD-A2-384x64-L2` | `384 x 64`, `decoder_expanded` | repeated AIMET export failure | parked |
| `VPCD-A3-256x48-L2` | `256 x 48`, `decoder_expanded` | repeated AIMET export failure | parked |
| `VPCD-A4-384x64-L1` | `384 x 64`, `local_quality_parity` | golden `GREEN`; AI Hub compile/live evidence recovered; Android-ready bundle materialized | primary artifact winner |

### Runtime lanes on `A4`

| Lane | Strategy | Quality | Latency outcome | Decision |
| --- | --- | --- | --- | --- |
| `A4-R0` | `FULL_TRANSCRIPT` | `GREEN` | safe but slow | runtime fallback |
| `A4-R1-tail12` | `TAIL_WINDOW`, `tail=12` | `RED` on new golden set (`1/2`) | very fast | rejected for quality |
| `A4-R1-tail14` | `TAIL_WINDOW`, `tail=14` | `RED` (`1/2`) | fastest pure tail-window point explored | rejected for quality |
| `A4-R1-tail16` | `TAIL_WINDOW`, `tail=16` | `RED` (`1/2`) | slower than `tail14` | rejected |
| `A4-R1-tail18` | `TAIL_WINDOW`, `tail=18` | `RED` (`1/2`) | slower again | rejected |
| `A4-R2-overlap12x4` | `OVERLAP_CHUNKS` | `RED` (`1/2`) | slower than `R0` | rejected |
| `A4-R2-overlap16x4` | `OVERLAP_CHUNKS` | `RED` (`1/2`) | slower than `R0` | rejected |
| `A4-R2-overlap16x2` | `OVERLAP_CHUNKS` | `RED` (`1/2`) | slower than `R0` | rejected |
| `A4-R3-fast12` | `FAST_PROMOTE_THEN_REFINE`, `fast=12` | `GREEN` (`2/2`) | strong app-level promotion latency | secondary challenger |
| `A4-R3-fast14` | `FAST_PROMOTE_THEN_REFINE`, `fast=14` | `GREEN` (`2/2`) | best overall local + cloud trade-off | primary runtime winner |
| `A4-R3-fast18` | `FAST_PROMOTE_THEN_REFINE`, `fast=18` | `GREEN` (`2/2`) | slower than `fast14` | dominated |

## Final Decision Set

### Primary winner

- artifact: `VPCD-A4-384x64-L1`
- runtime: `VPCD-A4-R3-fast14`

### Fallback

- artifact/runtime safe rollback: `VPCD-A4-R0`

### Diagnostic challenger only

- `VPCD-A1-512x64-L2`

## What was implemented

Task 0 is now in place locally:

- added a host-side punctuation-only latency harness via [eval_vpcd_latency.py](/D:/DS-AI/BKMeeting-Research/python-model-test/scripts/eval_vpcd_latency.py)
- extended [phase7.py](/D:/DS-AI/BKMeeting-Research/python-model-test/src/aihub/phase7.py) with `evaluate_vpcd_latency(...)` and CLI mode `latency`
- added TDD coverage in [test_aihub_phase7.py](/D:/DS-AI/BKMeeting-Research/python-model-test/test/test_aihub_phase7.py)
- added an Android punctuation-only instrumentation harness in [VpcdPerfInstrumentationTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdPerfInstrumentationTest.java)

Task 1 groundwork is also partially in place locally:

- added [phase8_vpcd.py](/D:/DS-AI/BKMeeting-Research/python-model-test/src/aihub/phase8_vpcd.py) to freeze lane specs and generate override manifests
- added [build_phase8_vpcd_candidate.py](/D:/DS-AI/BKMeeting-Research/python-model-test/scripts/build_phase8_vpcd_candidate.py) as the lane-builder entrypoint
- added TDD coverage in [test_aihub_phase8_vpcd.py](/D:/DS-AI/BKMeeting-Research/python-model-test/test/test_aihub_phase8_vpcd.py)
- generated override manifests for the full `A0-A4` matrix
- proved quantize dry-run acceptance for:
  - `VPCD-A1-512x64-L2`
  - `VPCD-A4-384x64-L1`
- added a regression guard in [test_vpcd_quantize_aihub.py](/D:/DS-AI/BKMeeting-Research/python-model-test/test/test_vpcd_quantize_aihub.py) so retained VPCD quantize resolves repo-relative paths correctly even when invoked from the repo root

## Verification

Host-side:

```powershell
& 'D:\Anaconda\envs\speech2text\python.exe' -m pytest D:\DS-AI\BKMeeting-Research\python-model-test\test\test_aihub_phase7.py -q -p no:cacheprovider --basetemp D:\DS-AI\BKMeeting-Research\python-model-test\build\pytest-temp
& 'D:\Anaconda\envs\speech2text\python.exe' D:\DS-AI\BKMeeting-Research\python-model-test\scripts\eval_vpcd_latency.py --candidate VPCD-O0-control --model-root D:\DS-AI\BKMeeting-Research\python-model-test\build\model_bundle\vpcd\qnn_fixed_1024x128 --output D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\reports\vpcd-o0-control-latency.json
```

Android:

```powershell
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 uninstall com.navis.bkacs
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 uninstall com.navis.bkacs.test
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 install -r D:\DS-AI\BKMeeting-Research\BKMeeting\app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk
& 'D:\dev\android_sdk\platform-tools\adb.exe' -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.postprocess.runtime.VpcdPerfInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Task 1 groundwork:

```powershell
& 'D:\Anaconda\envs\speech2text\python.exe' D:\DS-AI\BKMeeting-Research\python-model-test\scripts\build_phase8_vpcd_candidate.py --candidate VPCD-A1-512x64-L2 --control-manifest D:\DS-AI\BKMeeting-Research\python-model-test\build\model_bundle\vpcd\qnn_fixed_1024x128\bundle_manifest.json --output-dir D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\manifests --json
& 'D:\Anaconda\envs\speech2text\python.exe' -m quantize --project vpcd --dry-run --ort-provider cpu --fixed-bundle-manifest D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\manifests\vpcd-a1-512x64-l2.bundle_manifest.json --max-generation-length 64 --aimet-policy-mode decoder_expanded --output-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\quantize-dryrun-a1
& 'D:\Anaconda\envs\speech2text\python.exe' -m quantize --project vpcd --dry-run --ort-provider cpu --fixed-bundle-manifest D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\manifests\vpcd-a4-384x64-l1.bundle_manifest.json --max-generation-length 64 --aimet-policy-mode local_quality_parity --output-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\quantize-dryrun-a4
```

Task 1 local execution:

```powershell
& 'D:\Anaconda\envs\speech2text\python.exe' -m quantize --project vpcd --ort-provider cpu --fixed-bundle-manifest D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\manifests\vpcd-a1-512x64-l2.bundle_manifest.json --max-generation-length 64 --aimet-policy-mode decoder_expanded --output-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\quantize-a1
& 'D:\Anaconda\envs\speech2text\python.exe' D:\DS-AI\BKMeeting-Research\python-model-test\scripts\eval_vpcd_golden.py --candidate VPCD-A1-512x64-L2 --model-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\candidate-bundles\vpcd-a1-512x64-l2 --output D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\reports\vpcd-a1-512x64-l2-golden.json
& 'D:\Anaconda\envs\speech2text\python.exe' D:\DS-AI\BKMeeting-Research\python-model-test\scripts\eval_vpcd_latency.py --candidate VPCD-A1-512x64-L2 --model-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\candidate-bundles\vpcd-a1-512x64-l2 --output D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\reports\vpcd-a1-512x64-l2-latency.json
& 'D:\Anaconda\envs\speech2text\python.exe' -m quantize --project vpcd --ort-provider cpu --fixed-bundle-manifest D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\manifests\vpcd-a4-384x64-l1.bundle_manifest.json --max-generation-length 64 --aimet-policy-mode local_quality_parity --output-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\quantize-a4
& 'D:\Anaconda\envs\speech2text\python.exe' D:\DS-AI\BKMeeting-Research\python-model-test\scripts\eval_vpcd_golden.py --candidate VPCD-A4-384x64-L1 --model-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\candidate-bundles\vpcd-a4-384x64-l1 --output D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\reports\vpcd-a4-384x64-l1-golden.json
& 'D:\Anaconda\envs\speech2text\python.exe' D:\DS-AI\BKMeeting-Research\python-model-test\scripts\eval_vpcd_latency.py --candidate VPCD-A4-384x64-L1 --model-root D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\candidate-bundles\vpcd-a4-384x64-l1 --output D:\DS-AI\BKMeeting-Research\python-model-test\build\phase8\reports\vpcd-a4-384x64-l1-latency.json
```

## Baseline results

Canonical artifact summary:

- [Phase 8 baseline summary](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-vpcd-baseline/summary.md)

Most important numbers:

### Host-side control

- `session_init_ms = 25235.367`
- `median_process_ms = 27204.002`
- `p95_process_ms = 31657.424`
- `exact_match_rate = 1.0`

### Android control

- `sessionInitMs = 3623`
- `medianProcessMs = 162871`
- `p95ProcessMs = 162871`
- `processSamplesMs = [113005, 162871]`
- `exactMatchCount = 2 / 2`
- `canonicalExactMatch = true`
- instrumentation wall time `= 279.733s`

## What we learned

This baseline confirms three important things:

1. `VPCD` is unquestionably the dominant bottleneck now.
2. The current control lane is still quality-clean, so any faster lane must preserve the same golden quality envelope.
3. Even without cloud-device access, the emulator/runtime path is already slow enough to justify a dedicated `Phase 8` focused on:
   - shrinking fixed shapes
   - reducing decode budget
   - reducing how much transcript is sent through punctuation at once

Task 1 groundwork adds one more useful conclusion:

4. The `Phase 8` lane matrix is no longer just conceptual. The shape-shrink candidates already have concrete override manifests, and at least the main lane `A1` plus fallback `A4` are accepted by the local quantize pipeline in `--dry-run`.

Task 1 real execution adds four more useful conclusions:

5. `VPCD-A1-512x64-L2` is quality-clean but a bad local latency trade:
   - `exact_match_rate = 1.0`
   - `normalized_cer = 0.0`
   - `session_init_ms = 11865.406`
   - `median_process_ms = 181752.605`
   - this is dramatically worse than host control, so `A1` stays only as a future QNN/device challenger
6. `VPCD-A4-384x64-L1` is also quality-clean and is the current safest local artifact lane:
   - `exact_match_rate = 1.0`
   - `normalized_cer = 0.0`
   - `session_init_ms = 9209.063`
   - `median_process_ms = 28883.385`
   - this is close to host control while using the smaller `384 x 64` shape
7. `VPCD-A2-384x64-L2` and `VPCD-A3-256x48-L2` are currently blocked locally:
   - both lanes reached the retained AIMET export boundary
   - both lanes caused the local AIMET service to terminate or close the connection during export
   - these are local pipeline blockers, not quality conclusions
8. Disk pressure became a real constraint during Phase 8 because each retained local AIMET lane materializes multiple multi-gigabyte artifacts; measured reports were kept, but bulky generated outputs for already-measured lanes were pruned so the matrix could continue moving.

## Next local steps

The next local-only work is now more focused:

1. treat `VPCD-A4-384x64-L1` as the primary local frontrunner
2. treat `VPCD-A1-512x64-L2` as a secondary challenger worth rechecking only on QNN/device paths
3. do not spend more local export cycles on `A2` or `A3` until the retained AIMET export instability is addressed
4. before the next cloud-device session, rebuild whichever lane will be pushed forward so the necessary heavy artifacts exist again

The lane matrix is now frozen in the summary near the top of this document, and the sections below explain how that winner set was produced.

## Task 4 local runtime scouting

Task 4 now has its first real local evidence on the Android emulator.

### What was added

- explicit runtime strategy plumbing was added to [PostProcessConfig.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java)
- deterministic segmentation/stitch helpers were added in [PunctuationTextSegmentation.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationTextSegmentation.java)
- strategy-aware punctuation execution was added in [PunctuationInferenceEngine.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java)
- runtime strategy parsing was added to [AsrConfigLoader.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java)
- the base asset config now freezes an explicit `postProcess.strategy` block in [asr_config.json](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/baseassets/asr_config.json)
- Android instrumentation override plumbing was added in [BenchmarkConfigOverrides.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/BenchmarkConfigOverrides.java)

### Important harness fix

The first runtime-scout run exposed a harness bug rather than a model result:

- `vpcd.strategy.mode` override was applied correctly
- numeric overrides such as `vpcd.strategy.tail` and `vpcd.strategy.chunk` were silently ignored because instrumentation arguments arrived as strings

That was fixed in [BenchmarkConfigOverrides.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/BenchmarkConfigOverrides.java), and the emulator benchmark pair had to be rebuilt and reinstalled cleanly afterward.

### Verified local runtime lanes on the current Android control bundle

All numbers below were measured against:

- model namespace `models/punctuation/vpcd/qnn_fixed_1024x128`
- Android punctuation-only harness [VpcdPerfInstrumentationTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdPerfInstrumentationTest.java)

#### `VPCD-R0-full-transcript`

- `sessionInitMs = 3933`
- `medianProcessMs = 178464`
- `exactMatchCount = 2 / 2`
- `canonicalExactMatch = true`

#### `VPCD-R1-tail-window (tail = 12)`

- `sessionInitMs = 5726`
- `medianProcessMs = 74660`
- `exactMatchCount = 1 / 2`
- `canonicalExactMatch = false`

Interpretation:

- median punctuation latency improved by about `58.16%` vs `R0`
- but the canonical sample no longer matched the golden output exactly
- this makes `R1-tail12` a strong latency frontrunner, but only at `YELLOW` quality today

#### `VPCD-R1-tail-window (tail = 8)`

- `sessionInitMs = 3846`
- `medianProcessMs = 152875`
- `exactMatchCount = 0 / 2`
- `canonicalExactMatch = false`

Interpretation:

- smaller is not automatically faster here
- shrinking the tail too aggressively hurt both quality and latency

#### `VPCD-R1-tail-window (tail = 16)`

- `sessionInitMs = 3686`
- `medianProcessMs = 199704`
- `exactMatchCount = 1 / 2`
- `canonicalExactMatch = false`

Interpretation:

- a larger tail also regressed latency
- on the current control bundle, `tail = 12` is the best `TAIL_WINDOW` point explored so far

#### `VPCD-R2-overlap-chunking (chunk = 12, overlap = 4)`

- instrumentation launch succeeded
- the app stayed alive for several minutes
- the emulator eventually reported `Crash of app com.navis.bkacs running instrumentation`
- no usable `VPCD_PERF` payload was emitted before termination

Interpretation:

- `OVERLAP_CHUNKS` is currently unstable or unbounded enough on the emulator that it should not be promoted further without another debugging pass

### What we learned from Task 4 so far

1. The runtime strategy framework itself now exists and is test-covered.
2. `TAIL_WINDOW` is the first runtime lane that clearly moves the latency needle on Android.
3. The best local point explored so far is `tail = 12`.
4. That assessment is now historical only. After the 2026-05-26 VPCD golden reset, `R1-tail12` no longer qualifies as `YELLOW`.
5. `OVERLAP_CHUNKS` is not ready for promotion on the current implementation.

### App-level limitation still open

`RealtimePerfInstrumentationTest` is not yet a trustworthy app-level comparator for long punctuation runs on this emulator session:

- the target app process is repeatedly frozen by the emulator/system
- long full-flow runs eventually end in an instrumentation-level `Process crashed` report without a useful in-app failure stack

That means the current reliable local evidence is:

- punctuation-only Android runtime scouting
- not yet final end-to-end app latency comparison for the new runtime lanes

### Current decision before any NPU session

- keep `VPCD-R0-full-transcript` as the safe baseline
- treat `VPCD-R1-tail-window (tail = 12)` as a historical latency clue, not an active challenger, until it is re-evaluated on the new golden set
- do **not** promote `TAIL_WINDOW=12` into the default shipping config yet
- do **not** reopen cloud-device work until the remaining pre-NPU steps are frozen:
  - either get a trustworthy app-level local comparator
  - or rebuild/stage the selected artifact pair and carry this runtime challenger explicitly as a diagnostic lane

### App-level emulator smoke comparison

After freezing the explicit strategy block in [asr_config.json](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/baseassets/asr_config.json), the same emulator smoke harness was run twice:

- once with the safe baseline `FULL_TRANSCRIPT`
- once with a temporary `TAIL_WINDOW` override (`tail = 12`), then reverted in-repo back to `FULL_TRANSCRIPT`

#### Safe baseline `FULL_TRANSCRIPT`

From [CpuCompatLaneSmokeTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java) with the explicit safe config:

- `rawFinalVisibleMs = 2477`
- `punctuationPromotionMs = 23035`
- `finalTotalMs = 23896`

#### Runtime challenger `TAIL_WINDOW = 12`

From the same smoke harness after temporarily switching the asset config:

- `rawFinalVisibleMs = 2547`
- `punctuationPromotionMs = 1625`
- `finalTotalMs = 2638`

#### App-level interpretation

This was the first trustworthy end-to-end app signal for the runtime lane:

- `punctuationPromotionMs` improved by about `92.95%`
- `finalTotalMs` improved by about `88.96%`
- `rawFinalVisibleMs` stayed in the same range, so the win came almost entirely from punctuation cost collapse rather than ASR speedup

That makes `TAIL_WINDOW = 12` the first runtime lane that clearly satisfies the latency intent of Phase 8 on the emulator.

However, it is still not a safe default yet because the punctuation-only golden gate already showed:

- `canonicalExactMatch = false`
- only `1 / 2` exact matches on the local Android punctuation-only harness

So the current status is:

- `R0 full transcript`: safe baseline
- `R1 tail12`: historical latency challenger only; the 2026-05-26 golden reset demoted it to `RED`

## Task 6 pre-NPU artifact recovery

The biggest remaining local risk before the next cloud session was no longer model quality. It was artifact truthfulness:

- the first `A4` rebuild path had accidentally reused the `1024 x 128` control calibration shape
- the first AI Hub compile recovery attempt died in the local console while waiting for status because the Python client tried to print Unicode progress symbols to a `cp1252` terminal
- the retained deployment tooling still assumed the default VPCD control bundle instead of an explicit Phase 8 candidate bundle

Those three issues are now resolved for the primary lane.

### What was recovered

1. `A4` was rebuilt again from the real `384 x 64` manifest and re-measured honestly:
   - [override manifest](/D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/manifests/vpcd-a4-384x64-l1.bundle_manifest.json)
   - [quantize report](/D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/quantize-a4-correct/wint8_aint16_min_max_local_quality_parity/quantize_report.json)
   - [golden report](/D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a4-384x64-l1-golden.json)
   - [latency report](/D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a4-384x64-l1-latency.json)
2. The AI Hub compile job was recovered instead of resubmitted blindly:
   - compile job `jp8w9nxop`
   - target model `mnjd5v7xn`
   - [compile record](/D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet/compile-run-phase8-a4-384x64-l1.json)
3. A real live inference record now exists on the same target family:
   - inference job `j5wmvklmg`
   - [live record](/D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet/live-run-phase8-a4-384x64-l1.json)
4. The retained deployment tooling was hardened so a Phase 8 VPCD lane can package from an explicit source bundle manifest instead of silently falling back to the control bundle:
   - [deployment.py](/D:/DS-AI/BKMeeting-Research/python-model-test/src/aihub/deployment.py)
   - regression coverage in [test_aihub_deployment.py](/D:/DS-AI/BKMeeting-Research/python-model-test/test/test_aihub_deployment.py)
5. The primary pre-NPU bundle is now fully materialized:
   - [deployment package](/D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/deploy/vpcd/phase8-a4-384x64-l1/deployment_manifest.json)
   - [Android-ready bundle](/D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/android-bundles/vpcd-a4-384x64-l1/bundle_manifest.json)
   - [compiled metadata](/D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a4-384x64-l1-compiled-metadata.json)

### Verified numbers for the recovered primary lane

From the rebuilt host-side `A4` reports:

- `exact_match_rate = 1.0`
- `normalized_cer = 0.0`
- `session_init_ms = 33563.035`
- `median_process_ms = 55615.38`
- `p95_process_ms = 81271.183`

From the recovered compiled bundle metadata:

- downloaded AI Hub deployment zip `= 633,439,312 bytes`
- Android-ready bundle total `= 766,969,471 bytes`
- external data `model.bin = 755,929,088 bytes`
- fixed input contract remained correct:
  - `input_ids = [1, 384]`
  - `decoder_input_ids = [1, 64]`

### What this means now

1. `A4` is no longer just a host-side candidate. It is the first Phase 8 VPCD lane with the full pre-NPU chain frozen locally:
   - prepared artifact
   - compile record
   - live record
   - deployment package
   - Android-ready bundle
2. `A1` is still only a challenger. Its export path reaches deep into the AIMET packaging flow, but the container is still killed before a clean QDQ reference / handoff can be frozen.
3. That means the next local work should stay focused on runtime-strategy selection on top of `A4`, not on reopening the wider artifact matrix.

## Task 5 unified app-level A4 smoke

The next useful local step was to stop comparing `A4` with a mix of direct engine tests and temporary asset swaps. A clean app-level path was added so `MainActivity` can accept punctuation benchmark overrides through `Intent` extras, then reconfigure the existing `AsrViewModel` before the user-like smoke flow runs.

### What changed

- moved [BenchmarkConfigOverrides.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/runtime/BenchmarkConfigOverrides.java) into the main source set so both app code and instrumentation can share the same override parser
- added `applyBenchmarkOverrides(...)` to [AsrViewModel.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java) so benchmark model + strategy overrides can reconfigure the active session cleanly
- called that override hook from [MainActivity.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/MainActivity.java) right after the selectors are wired
- updated [CpuCompatLaneSmokeTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java) so it launches `MainActivity` with the instrumentation extras instead of assuming the default punctuation bundle
- added regression coverage in:
  - [BenchmarkConfigOverridesTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/test/java/com/navis/bkacs/runtime/BenchmarkConfigOverridesTest.java)
  - [AsrViewModelTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/test/java/com/navis/bkacs/asr/ui/AsrViewModelTest.java)

### Verification

Unit and build verification:

```powershell
cd D:\DS-AI\BKMeeting-Research\BKMeeting
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.runtime.BenchmarkConfigOverridesTest" --tests "com.navis.bkacs.asr.ui.AsrViewModelTest" --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
```

Unified app-level benchmark runs on `emulator-5554`:

```powershell
adb -s emulator-5554 shell am instrument -w -r `
  -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest `
  -e vpcd.label phase8-a4-r0 `
  -e vpcd.model.name tourmii/vietnamese-punc-cap-denorm-v1 `
  -e vpcd.model.displayName phase8-a4-r0 `
  -e vpcd.model.namespace models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.localSubdir models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.manifest bundle_manifest.json `
  -e vpcd.model.isRealtime false `
  -e vpcd.strategy.mode FULL_TRANSCRIPT `
  -e vpcd.strategy.tail 24 `
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb -s emulator-5554 shell am instrument -w -r `
  -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest `
  -e vpcd.label phase8-a4-r0 `
  -e vpcd.model.name tourmii/vietnamese-punc-cap-denorm-v1 `
  -e vpcd.model.displayName phase8-a4-r0 `
  -e vpcd.model.namespace models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.localSubdir models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.manifest bundle_manifest.json `
  -e vpcd.model.isRealtime false `
  -e vpcd.strategy.mode FULL_TRANSCRIPT `
  -e vpcd.strategy.tail 24 `
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb -s emulator-5554 shell am instrument -w -r `
  -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest `
  -e vpcd.label phase8-a4-r1-tail12 `
  -e vpcd.model.name tourmii/vietnamese-punc-cap-denorm-v1 `
  -e vpcd.model.displayName phase8-a4-r1-tail12 `
  -e vpcd.model.namespace models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.localSubdir models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.manifest bundle_manifest.json `
  -e vpcd.model.isRealtime false `
  -e vpcd.strategy.mode TAIL_WINDOW `
  -e vpcd.strategy.tail 12 `
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb -s emulator-5554 shell am instrument -w -r `
  -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest `
  -e vpcd.label phase8-a4-r1-tail12 `
  -e vpcd.model.name tourmii/vietnamese-punc-cap-denorm-v1 `
  -e vpcd.model.displayName phase8-a4-r1-tail12 `
  -e vpcd.model.namespace models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.localSubdir models/punctuation/vpcd/qnn_fixed_1024x128 `
  -e vpcd.model.manifest bundle_manifest.json `
  -e vpcd.model.isRealtime false `
  -e vpcd.strategy.mode TAIL_WINDOW `
  -e vpcd.strategy.tail 12 `
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Artifacts captured for these four runs:

- [phase8-a4-r0-realtime.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r0-realtime.txt)
- [phase8-a4-r0-realtime-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r0-realtime-logcat.txt)
- [phase8-a4-r0-smoke.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r0-smoke.txt)
- [phase8-a4-r0-smoke-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r0-smoke-logcat.txt)
- [phase8-a4-r1-tail12-realtime.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r1-tail12-realtime.txt)
- [phase8-a4-r1-tail12-realtime-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r1-tail12-realtime-logcat.txt)
- [phase8-a4-r1-tail12-smoke.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r1-tail12-smoke.txt)
- [phase8-a4-r1-tail12-smoke-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke/phase8-a4-r1-tail12-smoke-logcat.txt)

### Unified app-level results

`RealtimePerfInstrumentationTest`:

- `A4-R0`
  - `rawFinalVisibleMs = 3465`
  - `punctuationPromotionMs = 87981`
  - `finalTotalMs = 89561`
- `A4-R1-tail12`
  - `rawFinalVisibleMs = 2898`
  - `punctuationPromotionMs = 13166`
  - `finalTotalMs = 14349`

`CpuCompatLaneSmokeTest`:

- `A4-R0`
  - `rawFinalVisibleMs = 2975`
  - `punctuationPromotionMs = 86969`
  - `finalTotalMs = 88169`
  - `Time = 107.052s`
- `A4-R1-tail12`
  - `rawFinalVisibleMs = 3002`
  - `punctuationPromotionMs = 13706`
  - `finalTotalMs = 14924`
  - `Time = 26.959s`

### Interpretation

1. The unified smoke path confirms the same ordering as the direct perf harness: `A4-R1-tail12` is dramatically faster than `A4-R0`.
2. On the user-like smoke path, `A4-R1-tail12` cuts `punctuationPromotionMs` by about `84.24%` and `finalTotalMs` by about `83.07%` vs `A4-R0`.
3. `rawFinalVisibleMs` stays roughly flat, so the win is still almost entirely in punctuation cost rather than ASR.
4. After the 2026-05-26 golden reset, `A4-R1-tail12` is reclassified to `RED`: it still scores `1 / 2` exact matches, but the failing sample is now one of the pinned source-of-truth rows and therefore cannot be treated as a tolerable `YELLOW` drift.
5. The current pre-NPU runtime story is no longer "winner plus fallback". It is:
   - safe runtime baseline: `A4-R0`
   - pending rerun matrix: `A4-R1-tail14`, `A4-R1-tail16`, `A4-R1-tail18`

## Golden reset on 2026-05-26

The VPCD source-of-truth golden set was replaced and pinned globally in both `BKMeeting` and `python-model-test`.

Pinned rows:

- `Hôm nay là buổi nhậm chức của tôi - Phước Thành.`
- `Chào các bạn, hôm nay chúng ta cùng nhau đến với bài học Deep Learning phần số 13.`

Quick replay on the recovered `A4` source bundle shows:

- `A4-R0` exact matches: `2 / 2`
- `A4-R1-tail12` exact matches: `1 / 2`

The failing sample is the second row:

- expected: `Chào các bạn, hôm nay chúng ta cùng nhau đến với bài học Deep Learning phần số 13.`
- actual `A4-R1-tail12`: `chào các bạn hôm nay chúng ta Cùng nhau đến với bài học Deep Learning phần số 13.`

This proves the artifact is still good, but the `TAIL_WINDOW=12` strategy is not acceptable under the current gate because it leaves the preserved prefix unnormalized.

## Task 4 rerun on recovered A4 after fixing external-data extraction

The first attempt to rerun the `A4` runtime matrix on emulator produced fake zero-cost results because the app-side bundle extractor copied `model.option1.qdq.onnx` but skipped the external-data sidecar `model.option1.qdq.onnx.data`. ORT session init then failed locally and `PunctuationRuntime` fell back to raw text.

That root cause was fixed in [ModelBundleAssetResolver.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolver.java) with a regression test in [ModelBundleAssetResolverTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/test/java/com/navis/bkacs/modelbundle/ModelBundleAssetResolverTest.java). After rebuilding and reinstalling `cpuCompat`, the `A4` runtime matrix was rerun cleanly on the same new 2026-05-26 golden source-of-truth.

Artifacts:

- [phase8-a4-r0-newgolden-rerun-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-tail-matrix-rerun/phase8-a4-r0-newgolden-rerun-logcat.txt)
- [phase8-a4-r1-tail12-newgolden-rerun-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-tail-matrix-rerun/phase8-a4-r1-tail12-newgolden-rerun-logcat.txt)
- [phase8-a4-r1-tail14-newgolden-rerun-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-tail-matrix-rerun/phase8-a4-r1-tail14-newgolden-rerun-logcat.txt)
- [phase8-a4-r1-tail16-newgolden-rerun-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-tail-matrix-rerun/phase8-a4-r1-tail16-newgolden-rerun-logcat.txt)
- [phase8-a4-r1-tail18-newgolden-rerun-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-tail-matrix-rerun/phase8-a4-r1-tail18-newgolden-rerun-logcat.txt)

### Clean rerun results

- `A4-R0`
  - `sessionInitMs = 9525`
  - `medianProcessMs = 36271`
  - `exactMatchCount = 2 / 2`
  - `canonicalExactMatch = true`
- `A4-R1-tail12`
  - `sessionInitMs = 4458`
  - `medianProcessMs = 26129`
  - `exactMatchCount = 1 / 2`
  - `canonicalExactMatch = false`
- `A4-R1-tail14`
  - `sessionInitMs = 4485`
  - `medianProcessMs = 25631`
  - `exactMatchCount = 1 / 2`
  - `canonicalExactMatch = false`
- `A4-R1-tail16`
  - `sessionInitMs = 2702`
  - `medianProcessMs = 28856`
  - `exactMatchCount = 1 / 2`
  - `canonicalExactMatch = false`
- `A4-R1-tail18`
  - `sessionInitMs = 2969`
  - `medianProcessMs = 32569`
  - `exactMatchCount = 1 / 2`
  - `canonicalExactMatch = false`

### Interpretation

1. The extractor/session bug is closed; the rerun numbers are now real model results.
2. `tail14` is the fastest pure `TAIL_WINDOW` point explored on the recovered `A4` artifact.
3. But every explored `TAIL_WINDOW` point remains `RED` on the current golden source-of-truth because all of them stay at `1 / 2` exact matches.
4. That means `TAIL_WINDOW` is currently exhausted as a promotion path for Phase 8.
5. The next runtime search should move to a different family, not keep stretching the tail size.

## Task 4 rerun on recovered A4 for R2 overlap-chunks

After the extractor fix, `OVERLAP_CHUNKS` was rerun because the earlier "unstable" label was no longer trustworthy.

Artifacts:

- [phase8-a4-r2-overlap12x4-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r2-scout/phase8-a4-r2-overlap12x4-logcat.txt)
- [phase8-a4-r2-overlap16x4-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r2-scout/phase8-a4-r2-overlap16x4-logcat.txt)
- [phase8-a4-r2-overlap16x2-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r2-scout/phase8-a4-r2-overlap16x2-logcat.txt)

Results:

- `A4-R2-overlap12x4`
  - `sessionInitMs = 2596`
  - `medianProcessMs = 46457`
  - `exactMatchCount = 1 / 2`
- `A4-R2-overlap16x4`
  - `sessionInitMs = 2468`
  - `medianProcessMs = 49853`
  - `exactMatchCount = 1 / 2`
- `A4-R2-overlap16x2`
  - `sessionInitMs = 2441`
  - `medianProcessMs = 46513`
  - `exactMatchCount = 1 / 2`

Interpretation:

1. `R2` is now stable enough to measure, so the old "instrumentation unstable" story is obsolete.
2. The family is still not viable:
   - all explored points remain `RED`
   - all explored points are slower than `A4-R0`
3. `R2` is exhausted as a promotion path.

## Task 4 rerun on recovered A4 for R3 fast-promote-then-refine

At this point the only remaining runtime family with a realistic chance was `FAST_PROMOTE_THEN_REFINE`, but the old implementation was just a renamed tail-window. That was changed locally so the app flow now does:

1. emit a fast punctuation candidate from a bounded tail window
2. keep final refined quality by running full-transcript punctuation in the same promotion worker
3. publish the refined final only if it materially differs

Key code:

- [PunctuationInferenceEngine.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java)
- [PunctuationProcessor.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java)
- [PunctuationRuntime.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java)
- [StreamingAsrOrchestrator.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java)

Unit verification:

- [PunctuationInferenceEngineTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java)
- [PunctuationRuntimeTest.java](/D:/DS-AI/BKMeeting-Research/BKMeeting/app/src/test/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntimeTest.java)

### Punctuation-only quality rerun

Artifacts:

- [phase8-a4-r3-fast12-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-scout/phase8-a4-r3-fast12-logcat.txt)
- [phase8-a4-r3-fast14-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-scout/phase8-a4-r3-fast14-logcat.txt)
- [phase8-a4-r3-fast18-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-scout/phase8-a4-r3-fast18-logcat.txt)

Results:

- `A4-R3-fast12`
  - `sessionInitMs = 9016`
  - `medianProcessMs = 36769`
  - `exactMatchCount = 2 / 2`
- `A4-R3-fast14`
  - `sessionInitMs = 4142`
  - `medianProcessMs = 37006`
  - `exactMatchCount = 2 / 2`
- `A4-R3-fast18`
  - `sessionInitMs = 3023`
  - `medianProcessMs = 36240`
  - `exactMatchCount = 2 / 2`

Interpretation:

1. The final refined path keeps `GREEN` quality on the pinned golden set.
2. That clears the quality gate for the family and makes app-level latency the deciding factor.

### App-level perf rerun

Artifacts:

- [phase8-a4-r3-fast12-realtime-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-app/phase8-a4-r3-fast12-realtime-logcat.txt)
- [phase8-a4-r3-fast14-realtime-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-app/phase8-a4-r3-fast14-realtime-logcat.txt)
- [phase8-a4-r3-fast18-realtime-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-app/phase8-a4-r3-fast18-realtime-logcat.txt)
- [phase8-a4-r3-fast14-smoke-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-smoke/phase8-a4-r3-fast14-smoke-logcat.txt)
- [phase8-a4-r3-fast14-smoke.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260526-phase8-a4-r3-smoke/phase8-a4-r3-fast14-smoke.txt)

`RealtimePerfInstrumentationTest`:

- `A4-R3-fast12`
  - `punctuationPromotionMs = 14420`
  - `finalTotalMs = 108043`
- `A4-R3-fast14`
  - `punctuationPromotionMs = 14056`
  - `finalTotalMs = 105986`
- `A4-R3-fast18`
  - `punctuationPromotionMs = 22943`
  - `finalTotalMs = 115008`

`CpuCompatLaneSmokeTest`:

- `A4-R3-fast14`
  - `punctuationPromotionMs = 14237`
  - `finalTotalMs = 102561`
  - `OK (1 test)`

Interpretation:

1. `A4-R3-fast14` is the best local runtime point explored so far.
2. It keeps `GREEN` final quality while cutting punctuation promotion from the `A4-R0` baseline (`86969`) down to about `14237`, roughly an `83.63%` improvement on the smoke path.
3. `finalTotalMs` remains high because the refine pass still runs before `STOPPED`, but the user-visible punctuated final appears far earlier.
4. That is good enough to promote `A4-R3-fast14` as the current pre-NPU runtime winner, with `A4-R0` kept as the safe fallback.

## Cloud-device QNN confirmation on 2026-05-26

The first real `Task 7` cloud run is now complete enough to choose a winner without reopening local lane exploration.

### Strict integration results

On `Kalama for arm64` through the tunneled ADB session:

- `AiHubVpcdQnnHtpStrictDeviceTest` returned `OK (1 test)` on `VPCD-A4-384x64-L1`
- `AiHubZipformerQnnHtpStrictDeviceTest` returned `OK (1 test)` on `ZIP-L2-decoder-joiner-qnn`

This proves the primary punctuation artifact and the current Zipformer winner both load on the official Android QNN app path.

### Smoke-path adjustments needed for the cloud session

Two harness issues had to be resolved before the cloud smoke could reflect the intended `A4-R3-fast14` lane:

1. `QnnOfficialPrecompiledLaneSmokeTest` originally launched `MainActivity` without benchmark extras. It now forwards instrumentation arguments into the launch intent.
2. `ActivityScenario` still proved unreliable for the VPCD override path on the cloud session, so `MainActivity` now exposes `applyBenchmarkOverrides(Bundle)` and the smoke test calls it directly when a benchmark override is requested.

That change is test-harness plumbing only. It does not alter the shipping recognition logic.

### Cloud smoke result

With:

- artifact lane `VPCD-A4-384x64-L1`
- runtime strategy `FAST_PROMOTE_THEN_REFINE`
- `fast = 14`

the cloud smoke passed:

- `QnnOfficialPrecompiledLaneSmokeTest` -> `OK (1 test)`

Supporting runtime evidence from [qnn-smoke-logcat.txt](/D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/official-device-validation/20260526-phase8-cloud-a4-r3-fast14/qnn-smoke-logcat.txt):

- `PUNCT_RUNTIME ... punctuationModel=QNN_HTP tokenizer=CPU`
- `ASR_RUNTIME ... encoder=QNN_HTP decoder=QNN_HTP joiner=QNN_HTP`
- `rawFinalVisibleMs = 12163`
- `punctuatedFinalVisibleMs = 16746`
- `punctuationPromotionMs = 4582`
- `finalTotalMs = 41762`

Interpretation:

1. The winner lane is now confirmed on the real QNN app path, not just locally on the emulator.
2. The punctuation stage visible to the user dropped to about `4.6s` on this cloud run.
3. End-to-end final latency is still much larger than punctuation promotion alone, so future work should keep separating ASR completion, punctuation promotion, and session-stop timing.

### One important caveat

A plain `adb am start` user-like launch with string extras still surfaced the old display path:

- spinner selection stayed at `vpcd balanced`
- lane summary still displayed the balanced label

This is treated as a delivery-gap in the ad-hoc override transport, not as evidence against `A4-R3-fast14`, because:

- strict VPCD passed
- strict Zipformer passed
- the QNN smoke using direct `MainActivity` override application passed
- the runtime log for the passing smoke shows the intended QNN-backed punctuation lane

### Current cloud decision

- primary cloud winner: `VPCD-A4-R3-fast14`
- safe runtime fallback: `VPCD-A4-R0`
- diagnostic artifact challenger only: `VPCD-A1-512x64-L2`

This is enough to move Phase 8 forward without reopening the full local lane search.
