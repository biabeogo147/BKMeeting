# Phase 8 VPCD Realtime Acceleration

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

Current lane status is tracked in:

- [phase8-vpcd-lane-matrix.md](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/qnn/phase8-vpcd-lane-matrix.md)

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
4. That point is still `YELLOW`, not `GREEN`, because canonical exact match is lost.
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
- keep `VPCD-R1-tail-window (tail = 12)` as the current runtime challenger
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
- `R1 tail12`: very strong latency challenger, but still a `YELLOW` quality trade-off lane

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
4. `A4-R1-tail12` remains a `YELLOW` lane because its punctuation-only quality gate is still `1 / 2` exact matches, even though the canonical sample remains exact.
5. This is now the strongest pre-NPU local runtime story we have:
   - primary runtime challenger: `A4-R1-tail12`
   - safe runtime fallback: `A4-R0`
