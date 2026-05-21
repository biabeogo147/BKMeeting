# Phase 5.6 Results: Dual-Target Lane Detection

Date: 2026-05-21

## Outcome

Phase 5.6 is implemented.

BKMeeting now has two maintained Android packaging surfaces:

- `cpuCompat`
  - emulator-safe
  - CPU-safe local sanity path
- `qnnArm64`
  - physical Snapdragon path
  - custom QNN-enabled ORT runtime path

Inside the app, runtime detection and lane selection now distinguish:

- translated `arm64-v8a` on `x86_64` emulator
- physical `arm64` CPU-compatible installs
- physical `arm64` QNN-packaged installs

The app now auto-selects:

- emulator / CPU-safe target
  - ASR: `zipformer/fp32`
  - punctuation: `models/punctuation/vpcd/vpcd_balanced`
  - runtime: `CPU_ONLY`
- QNN-packaged physical `arm64` target
  - ASR: `zipformer/precompiled_qnn_onnx`
  - punctuation: `models/punctuation/vpcd/precompiled_qnn_onnx`
  - runtime: `AUTO_QNN_HTP_THEN_CPU`

## Code changes

Added runtime detection and lane-policy classes:

- `app/src/main/java/com/navis/bkacs/runtime/RuntimeTargetProfile.java`
- `app/src/main/java/com/navis/bkacs/runtime/RuntimeEnvironmentSnapshot.java`
- `app/src/main/java/com/navis/bkacs/runtime/RuntimeEnvironmentDetector.java`
- `app/src/main/java/com/navis/bkacs/runtime/RuntimeLaneDecision.java`
- `app/src/main/java/com/navis/bkacs/runtime/DefaultLaneSelector.java`
- `app/src/main/java/com/navis/bkacs/runtime/OrtRuntimeAvailabilityChecker.java`

Updated app wiring:

- `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- `app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java`
- `app/src/main/java/com/navis/bkacs/MainActivity.java`
- `app/src/main/res/layout/activity_main.xml`
- `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`

Updated catalog filtering:

- `app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- `app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`

Updated packaging:

- `app/build.gradle.kts`
  - added `cpuCompat` and `qnnArm64` flavors
  - isolated the arm64-only custom ORT AAR to `qnnArm64`
  - added `BuildConfig.QNN_RUNTIME_PACKAGED`
  - kept debug asset mirroring for local debug / instrumentation tasks

Added tests:

- `app/src/test/java/com/navis/bkacs/runtime/RuntimeEnvironmentDetectorTest.java`
- `app/src/test/java/com/navis/bkacs/runtime/DefaultLaneSelectorTest.java`
- `app/src/test/java/com/navis/bkacs/runtime/OrtRuntimeAvailabilityCheckerTest.java`
- `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

## Verification

Unit tests:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --tests "*RuntimeEnvironmentDetectorTest" --tests "*DefaultLaneSelectorTest" --tests "*OrtRuntimeAvailabilityCheckerTest" --tests "*AsrModelCatalogTest" --tests "*PunctuationModelCatalogTest" --no-daemon
```

Result:

- `BUILD SUCCESSFUL`

Build surfaces:

```powershell
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleQnnArm64Debug :app:assembleCpuCompatDebugAndroidTest --no-daemon
```

Result:

- `BUILD SUCCESSFUL`

Direct emulator smoke validation:

```powershell
adb install -r app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk
adb install -r app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk
adb shell am instrument -w -r -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Result:

- `OK (1 test)`
- run time: about `81.368` seconds

Observed behavior from the smoke path:

- app launches on emulator without `UnsatisfiedLinkError` from the arm64-only custom ORT JNI
- runtime lane summary reports CPU baseline rather than a false QNN candidate
- `Test Sample` completes end-to-end on emulator

## Documentation updates

Updated:

- `README.md`
- `docs/architecture/testing.md`
- `docs/qnn/playbook.md`
- `docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md`

These now document:

- the `cpuCompat` vs `qnnArm64` split
- the emulator-safe smoke command
- the requirement that translated `arm64-v8a` on emulator stays on the CPU-safe lane
