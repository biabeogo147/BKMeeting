# QNN Validation Log

This file records dated QNN runtime checkpoints and blockers.

For the maintained runbook, use `docs/qnn/playbook.md`.
For the canonical migration, runtime contract, and major execution steps, use `docs/qnn/android-qnn-official-migration.md`.

## 2026-05-22: Phase 3 cleanup closed with official lane still green

This checkpoint closes the repo-cleanup phase after the official Android QNN migration and re-proves the live lane on the Snapdragon 8 Gen 2 target.

### What was removed from live repo scope

- repo-vendored custom ORT Android lane
- legacy manually staged QNN JNI runtime directory
- legacy Hexagon skel asset directory
- legacy build/package/stage helper scripts
- vendored `onnxruntime-v1.17.1` source snapshot

### What was re-verified after cleanup

- local preflight:
  - `powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts`
- local builds:
  - `:app:testCpuCompatDebugUnitTest`
  - `:app:testQnnOfficialArm64DebugUnitTest`
  - `:app:assembleCpuCompatDebug`
  - `:app:assembleQnnOfficialArm64Debug`
  - `:app:assembleQnnOfficialArm64DebugAndroidTest`
- strict precompiled ASR on device:
  - `artifacts/official-device-validation/20260522-phase3-cleanup-precompiled-strict/11-precompiled-asr-strict.log`
- strict precompiled punctuation on device:
  - rerun directly through `adb shell am instrument ... AiHubVpcdQnnHtpStrictDeviceTest`
  - result: `OK (1 test)` in `150.962s`
- real app smoke on device:
  - rerun directly through `adb shell am instrument ... QnnOfficialPrecompiledLaneSmokeTest`
  - result: `OK (1 test)` in `164.742s`

### Probe note

The direct native QAIRT probe remains a diagnostic path, not the shipping proof:

- when rerun against the local QAIRT SDK `2.46.0.260424`, the standalone probe segfaulted before instrumentation
- the official app lane still loaded and executed strict precompiled sessions successfully on the same device
- `tools/qnn/run-qnn-device-validation.ps1` was updated so direct probe runs only when explicitly requested or when the full default ladder is requested

## 2026-05-22: Phase 2.5 unblock closed on `Kalama for arm64` / SM8550

This checkpoint closes the Phase 2.5 unblock loop on the Snapdragon 8 Gen 2 target and leaves Phase 3 technically unlocked.

### What was proven green

- precompiled ASR strict:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun14-precompiled-strict-regression/01-precompiled-strict-instrumentation.txt`
- precompiled punctuation strict:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun14-precompiled-strict-regression/01-precompiled-strict-instrumentation.txt`
- real app UI smoke on the same device:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun13-ui-smoke-awake/01-ui-smoke-instrumentation.txt`

### Root cause that actually blocked the real app flow

The real app-flow blocker was not a QNN provider-option mismatch.

It was a sample-path behavior bug:

- `runSample()` processed prerecorded audio much faster than real-time playback
- the orchestrator kept issuing partial decodes inside that prerecorded drain loop
- this repeatedly re-decoded the same growing segment and stretched the sample flow into minutes
- the strict precompiled sessions were already healthy; the user-visible blocker was the app-owned sample orchestration path

### Fix direction that unblocked the device

- keep the live microphone path behavior unchanged
- treat prerecorded sample playback as an offline sample mode
- stop spamming partial decodes during the prerecorded drain loop

Regression proof after the fix:

- no-postprocess sample-mode check:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun11-no-postprocess-sample-mode/01-no-postprocess-instrumentation.txt`
  - result: `OK (1 test)` in about `13s`

### Hosted-device caveat

The UI smoke requires the hosted device to be awake and unlocked before `ActivityScenario.launch(...)`.

If the cloud device is sleeping or locked:

- the app can launch into a valid runtime lane
- but `ActivityScenario` may observe the activity dropping to `STOPPED`
- and the smoke test will fail even though the runtime itself is healthy

The passing app-flow record for this checkpoint therefore uses an awake/unlocked device session.

## 2026-05-21: local ladder freeze and emulator-safe readiness reset

This checkpoint resets the local baseline so the next hosted-device session starts from a deterministic build, tunnel, and validation surface.

### Frozen runtime-package identity

- ORT commit:
  - `8f5c79cb63f09ef1302e85081093a3fe4da1bc7d`
- ORT AAR SHA256:
  - `DBCD1A3FA5AA88AEFDBFB24B59C49AEDFB95800978FAFB1D1252E2CE74CCE62E`
- QAIRT version:
  - `2.46.0.260424`
- Android SDK root:
  - `D:\dev\android_sdk`
- Android NDK root:
  - `D:\dev\android_sdk\android-ndk-r26c`
- Java runtime version:
  - `openjdk version "21" 2023-09-19`
  - `OpenJDK Runtime Environment (build 21+35-2513)`
  - `OpenJDK 64-Bit Server VM (build 21+35-2513, mixed mode, sharing)`
- ADB version:
  - `Android Debug Bridge version 1.0.41`
  - `Version 36.0.2-14143358`

### Frozen lane matrix and ladder order

- retained ASR lane:
  - `models/asr/zipformer/qnn_u16u8`
- retained punctuation lane:
  - `models/punctuation/vpcd/qnn_fixed_1024x128`
- precompiled ASR lane:
  - `models/asr/zipformer/precompiled_qnn_onnx`
- precompiled punctuation lane:
  - `models/punctuation/vpcd/precompiled_qnn_onnx`
- chosen ladder:
  - `probe -> retained strict -> precompiled strict -> benchmark`

### QAIRT inventory frozen on the Windows host

Host source directory:

- `D:\dev\android_sdk\qairt\2.46.0.260424\lib\aarch64-android`

Inventory:

```text
libcalculator.so
libGenie.so
libhta_hexagon_runtime_qnn.so
libhta_hexagon_runtime_snpe.so
libPlatformValidatorShared.so
libQnnChrometraceProfilingReader.so
libQnnCpu.so
libQnnCpuNetRunExtensions.so
libQnnDsp.so
libQnnDspNetRunExtensions.so
libQnnDspV66CalculatorStub.so
libQnnDspV66Stub.so
libQnnGenAiTransformer.so
libQnnGenAiTransformerModel.so
libQnnGpu.so
libQnnGpuNetRunExtensions.so
libQnnGpuProfilingReader.so
libQnnHta.so
libQnnHtaNetRunExtensions.so
libQnnHtp.so
libQnnHtpNetRunExtensions.so
libQnnHtpOptraceProfilingReader.so
libQnnHtpPrepare.so
libQnnHtpProfilingReader.so
libQnnHtpV68CalculatorStub.so
libQnnHtpV68Stub.so
libQnnHtpV69CalculatorStub.so
libQnnHtpV69Stub.so
libQnnHtpV73CalculatorStub.so
libQnnHtpV73Stub.so
libQnnHtpV75CalculatorStub.so
libQnnHtpV75Stub.so
libQnnHtpV79CalculatorStub.so
libQnnHtpV79Stub.so
libQnnHtpV81CalculatorStub.so
libQnnHtpV81Stub.so
libQnnIr.so
libQnnJsonProfilingReader.so
libQnnLpai.so
libQnnLpaiNetRunExtensions.so
libQnnLpaiProfilingReader.so
libQnnLpaiStub.so
libQnnModelDlc.so
libQnnNetRunDirectV68Stub.so
libQnnNetRunDirectV69Stub.so
libQnnNetRunDirectV73Stub.so
libQnnNetRunDirectV75Stub.so
libQnnNetRunDirectV79Stub.so
libQnnNetRunDirectV81Stub.so
libQnnSaver.so
libQnnSystem.so
libQnnTFLiteDelegate.so
libSNPE.so
libSnpeDspV66Stub.so
libSnpeHta.so
libSnpeHtpPrepare.so
libSnpeHtpV68CalculatorStub.so
libSnpeHtpV68Stub.so
libSnpeHtpV69CalculatorStub.so
libSnpeHtpV69Stub.so
libSnpeHtpV73CalculatorStub.so
libSnpeHtpV73Stub.so
libSnpeHtpV75CalculatorStub.so
libSnpeHtpV75Stub.so
libSnpeHtpV79CalculatorStub.so
libSnpeHtpV79Stub.so
libSnpeHtpV81CalculatorStub.so
libSnpeHtpV81Stub.so
```

Staged arm64 runtime package inside the app:

```text
libQnnHtp.so
libQnnHtpPrepare.so
libQnnHtpV68CalculatorStub.so
libQnnHtpV68Stub.so
libQnnHtpV69CalculatorStub.so
libQnnHtpV69Stub.so
libQnnHtpV73CalculatorStub.so
libQnnHtpV73Stub.so
libQnnHtpV75CalculatorStub.so
libQnnHtpV75Stub.so
libQnnHtpV79CalculatorStub.so
libQnnHtpV79Stub.so
libQnnHtpV81CalculatorStub.so
libQnnHtpV81Stub.so
libQnnSystem.so
```

### Local readiness results

- `com.navis.bkacs.runtime.CpuCompatLaneSmokeTest` passes again on the emulator-safe `cpuCompat` surface
- the failure was a UI-state race in `AsrViewModel` that could clear `tv_final` after `FinalResult`
- new local strict surface preparation is now present:
  - `tools/qnn/check-local-qnn-prereqs.ps1`
  - `tools/qnn/open-qdc-adb-tunnel.ps1`
  - `tools/qnn/run-qnn-device-validation.ps1`
- precompiled strict device tests now exist:
  - `com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest`
  - `com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest`

### Session-ready local checkpoint

- local preflight pass:
  - `powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts`
- local build freeze pass:
  - `.\gradlew.bat :app:verifyQnnRuntimePackageInputs :app:testDebugUnitTest :app:assembleQnnArm64Debug :app:assembleQnnArm64DebugAndroidTest --no-daemon`
- install-ready hosted-device artifacts:
  - `app/build/outputs/apk/qnnArm64/debug/app-qnnArm64-debug.apk`
  - `app/build/outputs/apk/androidTest/qnnArm64/debug/app-qnnArm64-debug-androidTest.apk`
- direct QAIRT probe binary is now rebuilt and staged at:
  - `tools/qnn/build/arm64-v8a/qnn_htp_probe`
- current probe host-build recipe:
  - host compiler: `C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Tools\Llvm\x64\bin\clang++.exe`
  - target triple: `aarch64-linux-android33`
  - NDK sysroot: `D:\dev\android_sdk\android-ndk-r26c\toolchains\llvm\prebuilt\linux-x86_64\sysroot`
  - NDK resource dir: `D:\dev\android_sdk\android-ndk-r26c\toolchains\llvm\prebuilt\linux-x86_64\lib\clang\17`
- hosted-session stop and pivot order is frozen before the next rerun:
  - run `probe -> retained strict -> precompiled strict` on the first tunneled target
  - if the direct probe still returns `14001`, stop app-level strict debugging on that target
  - first pivot: alternate QDC image on a Snapdragon target
  - second pivot: alternate hosted Snapdragon device if the image swap is unavailable
  - final pivot: local retail or dev-board target if hosted targets continue to reject `QnnDevice_create(...)`

### Emulator UI caveat on this host

The current headless `Pixel_8` emulator session is usable for instrumentation and view-hierarchy inspection, but not for trustworthy host-side tap/video evidence:

- `adb shell input tap` against the visually correct `uiautomator` bounds was rejected by `InputDispatcher` with `No new touched window`
- `dumpsys input` reported `com.navis.bkacs/.MainActivity` with `NO_INPUT_CHANNEL | NOT_VISIBLE`
- `screencap` returned a black frame
- `screenrecord` failed during mux finalization with `I/O error`

Interpretation:

- the repo-local emulator UI gate should remain the instrumentation smoke test, not raw host-side input injection on this machine
- this is not evidence against the app's `Test Sample` path, because the in-process smoke and sample-flow instrumentation are green again

### 2026-05-21: QDC probe-first rerun on `Taro for arm64`

The next hosted-device session used the frozen `qnnArm64` artifacts and stopped at the direct QAIRT probe gate, exactly as the current ladder requires.

Target and logs:

- device visibility:
  - `adb -H 127.0.0.1 -P 15037 devices -l`
  - `f9ed680c device product:taro model:Taro_for_arm64 device:taro`
- model check:
  - `adb -H 127.0.0.1 -P 15037 shell getprop ro.product.model`
  - `Taro for arm64`
- log root:
  - `artifacts/qnn-device-validation/20260521-taro-probe-first-rerun5/`

What succeeded before the probe:

- `app/build/outputs/apk/qnnArm64/debug/app-qnnArm64-debug.apk` installed successfully through the tunnel
- `app/build/outputs/apk/androidTest/qnnArm64/debug/app-qnnArm64-debug-androidTest.apk` installed successfully through the tunnel
- staged runtime package and rebuilt probe binary both pushed successfully to `/data/local/tmp/qnn_probe`

Automation fixes validated during this rerun:

- `tools/qnn/run-qnn-device-validation.ps1` now captures native stdout/stderr without aborting on harmless `adb push` stderr noise
- the same script now launches the probe via `/system/bin/linker64`
- `LD_LIBRARY_PATH` now includes both:
  - `/data/local/tmp/qnn_probe/arm64-v8a`
  - `/data/local/tmp/qnn_probe`

Observed direct QAIRT probe result on this target:

```text
backendBuildId=v2.46.0.260424121129
deviceGetPlatformInfo => QNN_SUCCESS
socModel=36 arch=69 signedPdSupport=true dlbcSupport=true vtcmSizeMb=8
deviceCreate(platformInfo) => 14001
deviceCreate(null) => 14001
deviceCreate(soc) => 14001
deviceCreate(arch) => 14001
deviceCreate(soc+arch) => 14001
deviceCreate(signedPd=false) => 14001
deviceCreate(signedPd=true) => 14001
```

Interpretation:

- this rerun reproduces the same blocker on a fresh `Taro for arm64` hosted target
- the blocker is still below ORT session wiring:
  - backend load succeeds
  - platform info succeeds
  - HTP device creation still fails for every tested config shape
- the current ladder stop condition is now triggered again on this target

Action taken:

- stopped before retained strict tests
- stopped before precompiled strict tests
- next session must pivot target first:
  - alternate QDC image on Snapdragon
  - alternate hosted Snapdragon device
  - local retail or dev-board fallback if hosted images still reject `QnnDevice_create(...)`

## 2026-05-10: physical-device fallback baseline

Observed on a Qualcomm Device Cloud Snapdragon session:

- SSH tunnel plus ADB remote host access worked
- app APK and `androidTest` APK both installed successfully
- `com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest` passed
- `com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest` passed

Strict HTP did not pass yet:

- `com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest` failed at the runtime packaging gate
- failure reason: the then-active Maven ORT artifact did not expose `OrtSession.SessionOptions.addQnn(Map<String, String>)`

What this proved:

- the Android runtime scaffolding was already sound on real hardware for CPU and AUTO fallback behavior
- the remaining blocker moved from app logic to runtime packaging

Related implementation note:

- the physical VPCD fallback run also surfaced a real bug in the fixed-shape CPU fallback path
- that bug was fixed in `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`

## 2026-05-11: local runtime package readiness

Local packaging completed after the original cloud session:

- custom ORT AAR built from vendored `third_party/onnxruntime-v1.17.1`
- current ORT commit recorded in the repo: `8f5c79cb63f09ef1302e85081093a3fe4da1bc7d`
- custom Java API surface now exposes:
  - `OrtProvider.QNN`
  - `OrtSession.SessionOptions.addQnn(Map<String, String>)`
- staged AAR:
  - `app/libs/onnxruntime-release.aar`
- staged QAIRT runtime libraries:
  - `app/src/main/jniLibs/arm64-v8a/`

Local readiness checks passed:

```powershell
.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Important caveat:

- staged QAIRT libraries did not explicitly include `libcdsprpc.so`
- if the next strict HTP run fails on backend or RPC bridge loading, inspect device image libraries and logcat before changing app logic

## 2026-05-11: strict rerun after backend-path fix

The next cloud-device rerun completed on the Snapdragon target behind the QDC tunnel on port `15037`.

### Root-cause fix applied before rerun

The first strict rerun with the staged custom AAR still crashed in native code after logging:

- `QNNExecutionProvider: No backend path provided.`

Root cause:

- BKMeeting's `QnnProviderOptions` added `backend_type` and `htp_performance_mode`
- it did not add the required `backend_path`
- ORT's own vendored QNN tests use the backend sonames directly on non-Windows:
  - `libQnnHtp.so`
  - `libQnnCpu.so`

Fix:

- `app/src/main/java/com/navis/bkacs/runtime/QnnProviderOptions.java` now adds:
  - `backend_path = libQnnHtp.so` for `QNN_HTP`
  - `backend_path = libQnnCpu.so` for `QNN_CPU`
- unit coverage was tightened in:
  - `app/src/test/java/com/navis/bkacs/runtime/QnnProviderOptionsTest.java`
  - `app/src/test/java/com/navis/bkacs/runtime/OrtSessionOptionsFactoryTest.java`

Verification after the patch:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.navis.bkacs.runtime.QnnProviderOptionsTest" --tests "com.navis.bkacs.runtime.OrtSessionOptionsFactoryTest" --no-daemon
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
```

All four commands passed locally.

### ASR strict result

`com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest` no longer crashes.

It now fails cleanly with:

- `ORT_FAIL`
- `This session contains graph nodes that are assigned to the default CPU EP, but fallback to CPU EP has been explicitly disabled by the user.`

Interpretation:

- QNN provider registration now succeeds
- the backend-path packaging blocker is resolved
- the selected ASR encoder session still contains nodes that ORT wants to place on CPU when strict fallback is disabled

### VPCD strict result

`com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest` now fails with the same strict error:

- `ORT_FAIL`
- `This session contains graph nodes that are assigned to the default CPU EP, but fallback to CPU EP has been explicitly disabled by the user.`

Interpretation:

- punctuation strict bring-up has moved past Java API and backend-path issues
- the remaining blocker is not missing native packaging
- further backend evidence is required before calling this a graph-coverage issue

### AUTO mode result on the QNN-capable target

The default AUTO tests failed at first because their assertion helper expects CPU fallback on non-QNN targets.

Observed message:

- `AUTO test saw QNN success without opt-in. Pass qnn.auto.allowQnn=true when validating on a QNN-capable target.`

Rerun with opt-in:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.auto.allowQnn true \
  -e class com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.auto.allowQnn true \
  -e class com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Both passed on the Snapdragon target.

Interpretation:

- the QNN runtime package is present and ORT reaches QNN backend setup on the device
- the strict CPU-assignment error is real, but it is not enough on its own to prove a graph-coverage issue
- more backend-level evidence is required before changing model graphs or provider policy

## 2026-05-11: AUTO truthfulness patch and hosted-device HTP blocker

The next device investigation added two important findings.

### AUTO mode used to over-report QNN success

Verbose ORT logs showed that the earlier AUTO pass on the hosted Snapdragon device was misleading:

- ORT loaded the QNN provider options
- ORT added the default CPU EP
- QNN backend setup then failed
- the session still ran because ORT silently fell back to CPU

This meant "AUTO passed with `qnn.auto.allowQnn=true`" did not prove HTP execution.

### Repo fix: AUTO now probes strict QNN first

BKMeeting now forces a strict QNN probe before accepting AUTO QNN selection for:

- `app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`

Supporting assignment helpers were added in:

- `app/src/main/java/com/navis/bkacs/runtime/AsrProviderAssignment.java`
- `app/src/main/java/com/navis/bkacs/runtime/PunctuationProviderAssignment.java`

Result:

- if strict probe fails, AUTO immediately recreates CPU sessions
- runtime diagnostics now report CPU fallback truthfully instead of pretending QNN success

### Device result after the AUTO truthfulness patch

Reruns on the hosted Snapdragon device, without `qnn.auto.allowQnn=true`, now pass for the right reason:

- `com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest`
- `com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest`

Key log evidence from both AUTO and STRICT reruns:

```text
LoadBackend succeed.
InitializeBackend succeed.
QNN SetupBackend failed Failed to create device. Error: 14001
```

Using the staged QAIRT headers, `14001` maps to:

```text
QNN_DEVICE_ERROR_INVALID_CONFIG
```

What this changes:

- the current hosted-device blocker is not yet proven to be graph coverage
- the immediate blocker is HTP device creation with invalid config on the QDC image
- the strict CPU-EP error is downstream of QNN backend setup failure on this device

Additional check:

- passing explicit hints `soc_model=36`, `htp_arch=69`, and `device_id=0` did not clear the `14001` failure on the hosted device

### Direct QAIRT probe outside ORT

To separate app wiring from backend/device behavior, BKMeeting now includes:

- `tools/qnn/qnn_htp_probe.cpp`

This probe was cross-compiled with the Android NDK, pushed to the hosted device together with the staged QAIRT `.so` files, and run with:

```bash
LD_LIBRARY_PATH=/data/local/tmp/qnn_probe ./qnn_htp_probe
```

Observed result on the hosted Snapdragon device:

```text
backendBuildId=v2.46.0.260424121129
deviceGetPlatformInfo => QNN_SUCCESS
socModel=36 arch=69 signedPdSupport=true dlbcSupport=true vtcmSizeMb=8
deviceCreate(platformInfo) => 14001
deviceCreate(null) => 14001
deviceCreate(soc) => 14001
deviceCreate(arch) => 14001
deviceCreate(soc+arch) => 14001
deviceCreate(signedPd=false) => 14001
deviceCreate(signedPd=true) => 14001
```

This is the strongest current evidence in the repo:

- the hosted-device HTP blocker reproduces outside ORT
- the problem is not BKMeeting session wiring
- the problem is not only ORT provider partitioning
- the next hypothesis set is:
  - hosted-device HTP policy or capability limitation
  - QAIRT userspace and device-image compatibility mismatch
  - a required device-creation mode that ORT and the current probe do not yet supply

## Current next step

The repo is now past the packaging bring-up phase.

The next investigation should focus on hosted-device HTP bring-up before any graph refactor:

1. inspect why QNN HTP device creation returns `QNN_DEVICE_ERROR_INVALID_CONFIG`
2. verify whether the hosted device image provides every required RPC and system dependency
3. compare the current provider-option set against the hosted-device requirements
4. only after HTP device creation succeeds, return to strict graph coverage and partitioning work
