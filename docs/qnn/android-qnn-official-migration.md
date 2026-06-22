# Official Android QNN Migration

This is the canonical migration document for `BKMeeting`'s Android QNN lane.

Use this file when you need all three of these in one place:

- the current official Android QNN runtime contract
- the migration story from CPU-safe Android baseline to Snapdragon NPU bring-up
- the major execution steps, commands, and outcomes that proved the lane

For the maintained operator runbook, use `docs/qnn/playbook.md`.
For dated checkpoints and artifact links, use `docs/qnn/validation-log.md`.
For alternate Qualcomm-aligned deployment options, use `docs/qnn/qualcomm-official-pipeline-options.md`.

## Current official Android QNN lane

The live repo now keeps two Android runtime surfaces:

- `cpuCompat`
  - emulator-safe and CPU-safe development lane
  - default local sanity path
- `qnnOfficialArm64`
  - physical Snapdragon lane
  - official Android QNN Maven runtime lane
  - repo-owned support shims under `app/src/qnnOfficialArm64/`

The live runtime and build contract is:

- `compileSdk = 36`
- `targetSdk = 36`
- `minSdk = 33`
- CPU-safe ORT lane:
  - `com.microsoft.onnxruntime:onnxruntime-android:1.19.2`
- official Android QNN lane:
  - `com.microsoft.onnxruntime:onnxruntime-android-qnn:1.24.3`
  - `com.qualcomm.qti:qnn-runtime:2.45.0`

The app no longer depends on:

- a repo-vendored ORT Android AAR
- a vendored ORT source snapshot for shipping app builds
- manually staged QAIRT JNI runtime directories
- manually staged Hexagon skel asset directories

## Runtime and packaging contract

### Java API surface

The app targets the official Java surface exposed by the Android QNN Maven lane:

- `ai.onnxruntime.OrtSession.SessionOptions.addQnn(Map<String, String>)`

### Packaging rules

The live lane must keep these rules true:

- `cpuCompat` remains the emulator-safe control lane
- `qnnOfficialArm64` resolves native runtime content from Maven artifacts
- `qnnOfficialArm64` release delivery stays bundle-based, not single-APK based
- official support libraries remain staged only under:
  - `app/src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a/`
- debug APKs mirror `modelassets` into the base APK so IntelliJ Run builds are self-contained
- release builds keep the unchanged offline model surface inside the install-time `modelassets` asset pack

### Provider-option contract

The minimum HTP provider configuration is:

- `backend_path=libQnnHtp.so`
- `htp_performance_mode=balanced`
- `profiling_level=off`

Optional force-target fields are still allowed for strict validation:

- `soc_model`
- `htp_arch`
- `device_id`

The live lane must not:

- build absolute backend-library paths in app code
- mutate `LD_LIBRARY_PATH` or `ADSP_LIBRARY_PATH` from app-owned runtime glue
- extract skels from assets to re-create the deleted manual QAIRT lane

## Migration chronology and major decisions

Each step below records what changed, the key commands used, and the result that unlocked the next step.

### Step 1: Reproduce the emulator state as a real user

Goal:

- prove whether the emulator session itself was blocking normal interaction

Key commands:

```powershell
emulator -list-avds
Get-Content <ANDROID_AVD_HOME>\Pixel_8.avd\emu-launch-params.txt
$env:ANDROID_AVD_HOME='<ANDROID_AVD_HOME>'
emulator -avd Pixel_8 -no-snapshot-load
adb shell dumpsys input
adb shell screencap -p /sdcard/screen.png
```

Result:

- the AVD was healthy, but the prior session had been launched hidden
- hidden-window mode broke host-side taps and screenshots
- after relaunching normally, emulator interaction became trustworthy again

### Step 2: Freeze a CPU-safe baseline before changing the NPU lane

Goal:

- preserve a known-good Android control path while QNN work moved

Key command:

```powershell
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
```

Result:

- `cpuCompat` stayed buildable and usable on emulator
- this lane became the long-lived baseline for UI and sample-flow verification

### Step 3: Fix IntelliJ `MODEL_LOAD_FAILED`

Goal:

- explain why IDE Run could launch the app but fail model loading immediately

Key commands:

```powershell
.\gradlew.bat clean :app:packageCpuCompatDebug --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug --no-daemon
```

Result:

- debug packaging had been too tightly keyed to certain task names
- `package<Variant>Debug` builds could miss `modelassets`
- debug APKs now mirror assets into the base APK so install-and-run behavior matches user expectations

### Step 4: Freeze the legacy custom ORT / manual QAIRT lane

Goal:

- stop investing in the old `qnnArm64` path and force all new work into the official lane

Key command:

```powershell
git log --oneline --decorate -n 12
```

Result:

- the repo committed to `cpuCompat` plus `qnnOfficialArm64`
- the old custom AAR and manual QAIRT staging path became migration-only history

### Step 5: Implement `qnnOfficialArm64`

Goal:

- replace the repo-vendored ORT Android lane with official Maven artifacts

Key commands:

```powershell
.\gradlew.bat :app:testQnnOfficialArm64DebugUnitTest --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64Debug --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Result:

- the new flavor resolved `onnxruntime-android-qnn` and `qnn-runtime` from Maven
- the runtime bootstrap moved to the new official-lane contract
- packaging no longer depended on the deleted custom AAR lane

### Step 6: Align precompiled artifacts to Snapdragon 8 Gen 2

Goal:

- eliminate runtime/model drift in the official precompiled lane

Key commands:

```powershell
python <PYTHON_MODEL_TEST_ROOT>\compile_precompiled.py --device "Samsung Galaxy S23 (Family)" --qairt-version 2.45
.\gradlew.bat :app:assembleQnnOfficialArm64Debug --no-daemon
```

Result:

- AI Hub precompiled artifacts were regenerated for `SM8550`
- the earlier `Using newer context binary on old SDK` failure disappeared

### Step 7: Prove strict precompiled sessions on Snapdragon

Goal:

- prove real QNN HTP execution before claiming the lane worked

Key commands:

```powershell
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug.apk
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/androidTest/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug-androidTest.apk
adb -H 127.0.0.1 -P 15037 shell am instrument -w -e class com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -H 127.0.0.1 -P 15037 shell am instrument -w -e class com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Result:

- precompiled ASR strict passed
- precompiled punctuation strict passed
- NPU bring-up was proven in the official lane

### Step 8: Diagnose the real app-flow blocker

Goal:

- explain why strict tests were green but the user-visible sample path still felt broken

Key commands:

```powershell
adb -s emulator-5554 exec-out uiautomator dump /dev/tty
adb -s emulator-5554 exec-out screencap -p > artifacts/android-ui/.../mid.png
adb -H 127.0.0.1 -P 15037 shell am instrument -w -e class com.navis.bkacs.runtime.QnnOfficialPrecompiledLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Result:

- the remaining blocker was not a QNN provider-option mismatch
- the bug lived in the app-owned sample-flow partial-decode loop

### Step 9: Recover realtime partial UX without reviving the old slowdown

Goal:

- restore visible incremental transcript updates in `TEST SAMPLE`
- keep final punctuated output intact
- avoid the earlier offline sample decode storm

Key commands:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat clean :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
adb -s emulator-5554 uninstall com.navis.bkacs
adb -s emulator-5554 uninstall com.navis.bkacs.test
adb -s emulator-5554 install -r app\build\outputs\apk\cpuCompat\debug\app-cpuCompat-debug.apk
adb -s emulator-5554 install -r app\build\outputs\apk\androidTest\cpuCompat\debug\app-cpuCompat-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.runtime.SampleFlowInstrumentationTest#runSample_emitsPartialBeforeFinalResult_withDefaultConfig com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Result:

- sample mode now emits raw incremental partial text again
- final UI still shows the punctuated result
- the CPU-safe emulator path proves the shared app contract end-to-end

### Step 10: Remove the frozen legacy scope

Goal:

- leave no dual path behind after the official lane was proven

Key command:

```powershell
git status --short
```

Result:

These legacy paths were removed from live repo scope:

- `third_party/onnxruntime-v1.17.1/`
- `app/libs/onnxruntime-release.aar`
- `tools/qnn/build-ort-android-qnn.ps1`
- `tools/qnn/package-ort-android-qnn-aar.ps1`
- `tools/qnn/stage-qairt-runtime.ps1`
- `app/src/main/jniLibs/arm64-v8a/`
- `app/src/main/qnnassets/qnn/hexagon/`
- `app/src/main/java/com/navis/bkacs/runtime/QnnHtpRuntimeEnvironment.java`

### Step 11: Re-prove the official lane after cleanup

Goal:

- make sure the repo stayed green after the deletion phase

Key commands:

```powershell
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:testQnnOfficialArm64DebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64Debug --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
```

Result:

- local build/test surfaces stayed healthy
- strict precompiled device proofs and real app smoke stayed green on `SM8550`

## Major blockers and their resolutions

### IntelliJ Run missing model assets

Resolved by widening debug asset mirroring so self-contained debug APKs always include the manifest-driven model bundles.

### Hosted-device `14001` on the old lane

The earlier `QNN_DEVICE_ERROR_INVALID_CONFIG (14001)` investigation was useful historically because it proved the hosted-device blocker existed below ORT and below app session wiring. That analysis is no longer a live troubleshooting entrypoint because the repo now ships on the official lane and uses strict precompiled proofs instead.

### Sample-mode partial regression

The user-visible regression was caused by treating prerecorded audio like live audio in the partial loop. The fix was to keep partials enabled, but throttle sample-mode emission and reuse partial results so the user sees realtime text again without dragging the sample run into a long decode storm.

## Final repo state

The repo is complete for the official Android QNN migration when judged against the maintained lane:

- `cpuCompat` remains the emulator-safe control surface
- `qnnOfficialArm64` is the live Snapdragon lane
- `qnnOfficialArm64` release truth is `AAB -> split/APKS delivery`, not a single tappable APK
- precompiled ASR and punctuation strict tests prove real HTP execution
- the real app smoke test proves the user-facing lane on device
- the sample UI contract is guarded on emulator:
  - partial text appears before final
  - final clears realtime and preserves the punctuated final text

One caveat remains:

- direct native QAIRT probe with local SDK `2.46.0.260424` is treated as diagnostic only
- shipping proof is the app-owned strict and smoke path, not standalone probe parity
- any future strict single-APK reopen must first change one of:
  - packaging architecture
  - shipped offline payload size
  - distribution model

## Where to look next

- `docs/qnn/playbook.md`
  - how to build, install, validate, and rerun the live lane
- `docs/qnn/validation-log.md`
  - dated checkpoints, artifact folders, and the latest green evidence
- `docs/qnn/qualcomm-official-pipeline-options.md`
  - when you need to compare this ORT-based lane with other Qualcomm-aligned deployment paths
