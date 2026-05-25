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

## Next local steps

The next local-only work should follow the `Phase 8` plan order:

1. build the shape-shrink candidate matrix
   - `512x64`
   - `384x64`
   - `256x48`
   - `384x64-L1` fallback
2. run real quantize/export for the generated lanes
3. run host-side golden + latency gates for every candidate
4. only benchmark surviving candidates on Android

Current lane status is tracked in:

- [phase8-vpcd-lane-matrix.md](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/qnn/phase8-vpcd-lane-matrix.md)
