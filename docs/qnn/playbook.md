# QNN Playbook

This is the maintained end-to-end runbook for getting a model from `python-model-test` into `BKMeeting` and validating it on Qualcomm QNN HTP.

Use this file for the current operator path.
Use `docs/qnn/android-qnn-official-migration.md` for the migration story, runtime contract, and executed steps that produced the current official lane.
Use `docs/qnn/qualcomm-official-pipeline-options.md` when you want the Qualcomm-official path options before choosing or revising the repo workflow.
Use `docs/qnn/validation-log.md` for dated results and blockers.

This file should stay imperative and current-state focused.
Historical decision trails belong in `docs/improvement-process/` or `docs/qnn/validation-log.md`, not here.

## Scope

The current target slice is:

- ASR
  - `models/asr/zipformer/qnn_u16u8`
  - `models/asr/zipformer/precompiled_qnn_onnx`
  - first QNN target: encoder
  - CPU in the first slice: decoder and joiner
- punctuation
  - `models/punctuation/vpcd/qnn_fixed_1024x128`
  - `models/punctuation/vpcd/precompiled_qnn_onnx`
  - first QNN target: `model.mobile.onnx`
  - CPU in the first slice: tokenizer encode and decode graphs

The CPU baselines remain:

- `models/asr/zipformer/fp32`
- `models/punctuation/vpcd/vpcd_balanced`

For local sanity and emulator work, keep these packaging surfaces separate:

- `cpuCompat`
  - emulator-safe
  - CPU-safe local sanity path
  - translated `arm64-v8a` on `x86_64` emulator must still stay on this lane
- `qnnOfficialArm64`
  - physical Snapdragon path only
  - official Android QNN Maven runtime lane
  - repo-owned support shims under `app/src/qnnOfficialArm64/`

## What "NPU-ready" means in this repo

A model is ready for strict Android QNN validation only when all of these are true:

- the ONNX graph is quantized in a QNN-friendly QDQ form
- the graph uses fixed shapes where QNN HTP requires them
- the bundle manifest records the right metadata
- the bundle is synced into `BKMeeting/modelassets`
- the app resolves the official Android QNN runtime lane and packages the required support shims
- strict validation passes on a real Snapdragon target

Quantized alone is not enough.

## Source-of-truth split

### `python-model-test` owns

- export
- quantization
- fixed-shape candidate preparation
- bundle verification
- QNN preflight verification
- AI Hub Android-bundle synthesis from retained deployment packages
- Android bundle sync handoff

### `BKMeeting` owns

- manifest-driven Android loading
- provider-aware runtime wiring
- official Android QNN Maven integration
- packaged support-library extraction for the official lane
- physical-device strict validation
- benchmark and promotion decision

## Prerequisites

Commands below assume:

- `python`, `adb`, `ssh`, `java`, and `ninja` are available on `PATH`
- or you replace them locally before running commands

The helper scripts under `tools/qnn/` are designed to be machine-portable:

- repo-owned paths default relative to the cloned repo root
- host-owned paths prefer environment variables
- supported environment variables:
  - `ANDROID_SDK_ROOT` or `ANDROID_HOME`
  - `ANDROID_NDK_ROOT`
  - `JAVA_HOME`
  - `QNN_SDK_ROOT` or `QAIRT_ROOT`

For the Android runtime lane, decide these inputs first:

- ONNX Runtime Android QNN artifact version
- QAIRT/QNN runtime version
- QAIRT SDK version for direct native probe parity
- Android SDK root
- Android NDK root
- Android API level
- target ABI: `arm64-v8a`

Current repo notes:

- the maintained helper scripts live under `tools/qnn/`
- the app runtime lane is resolved from Maven, not from a vendored ORT source snapshot
- QAIRT `2.46.0.260424` prefers Windows-host NDK `r26c`
- the maintained helper-script baseline now targets Windows-host NDK `r26c`
- the direct native probe now sources QNN runtime libraries from the local QAIRT SDK under `lib/aarch64-android`

## Frozen validation inputs

Freeze these exact inputs before any hosted-device rerun.

### Runtime package identity

- ONNX Runtime Android QNN artifact:
  - `com.microsoft.onnxruntime:onnxruntime-android-qnn:1.24.3`
- Qualcomm Android QNN runtime artifact:
  - `com.qualcomm.qti:qnn-runtime:2.45.0`
- QAIRT version:
  - `2.46.0.260424`
- Android SDK root:
  - `<ANDROID_SDK_ROOT>`
- Android NDK root:
  - `<ANDROID_NDK_ROOT>`
- Java runtime version:
  - `openjdk version "21" 2023-09-19`
  - `OpenJDK Runtime Environment (build 21+35-2513)`
  - `OpenJDK 64-Bit Server VM (build 21+35-2513, mixed mode, sharing)`
- ADB version:
  - `Android Debug Bridge version 1.0.41`
  - `Version 36.0.2-14143358`
- QAIRT library inventory:
  - see `docs/qnn/validation-log.md` for the fully pinned host-side `lib/aarch64-android` inventory captured on `2026-05-21`
- packaged support-library inventory in the app:
  - `libc++.so`
  - `libcutils.so`
  - `libhardware.so`
  - `libhidlbase.so`
  - `libutils.so`

### Validation lanes

- retained ASR lane:
  - `models/asr/zipformer/qnn_u16u8`
- retained punctuation lane:
  - `models/punctuation/vpcd/qnn_fixed_1024x128`
- precompiled ASR lane:
  - `models/asr/zipformer/precompiled_qnn_onnx`
- precompiled punctuation lane:
  - `models/punctuation/vpcd/precompiled_qnn_onnx`

### Validation order

- `probe -> retained strict -> precompiled strict -> benchmark`

### Helper scripts

- local preflight:
  - `powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1`
- tunnel setup:
  - `powershell -ExecutionPolicy Bypass -File .\tools\qnn\open-qdc-adb-tunnel.ps1 -PrivateKeyFile <KEY> -RemoteHost <QDC_HOST> -LocalAdbPort 15037`
- hosted-device ladder runner:
  - `powershell -ExecutionPolicy Bypass -File .\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037`

## Quick Start: Build And Run BKMeeting On NPU

Use this section when the model bundles are already synced into `BKMeeting/modelassets` and you want the shortest current path to run the Android app on Snapdragon NPU.

Current precompiled target assumptions in the repo:

- device family in bundle manifests:
  - `Samsung Galaxy S23 (Family)`
- precompiled bundle runtime pin:
  - `qairt_version = 2.45`
- app runtime lane:
  - `qnnOfficialArm64`

### 1. Check local prerequisites

Run from `BKMeeting/`:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1
```

This should confirm:

- Android SDK / NDK are discoverable
- QAIRT SDK is discoverable
- official support libs exist under `app/src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a/`

### 2. Build the NPU app lane

```powershell
.\gradlew.bat :app:assembleQnnOfficialArm64Debug :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Then confirm the built artifacts exist:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
```

### 3. Open the Snapdragon tunnel

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\open-qdc-adb-tunnel.ps1 `
  -PrivateKeyFile <PRIVATE_KEY_FILE> `
  -RemoteHost <QDC_SESSION_REMOTE_HOST> `
  -LocalAdbPort 15037
```

### 4. Verify the tunneled device

```bash
adb -H 127.0.0.1 -P 15037 devices -l
adb -H 127.0.0.1 -P 15037 shell getprop ro.product.model
```

Expected current target:

- `Kalama for arm64`

### 5. Install the app

If you hit `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, uninstall the old package once:

```bash
adb -H 127.0.0.1 -P 15037 uninstall com.navis.bkacs
adb -H 127.0.0.1 -P 15037 uninstall com.navis.bkacs.test
```

Install the app and test APK:

```bash
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug.apk
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/androidTest/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug-androidTest.apk
```

### 6. Launch the app manually

```bash
adb -H 127.0.0.1 -P 15037 shell am start -n com.navis.bkacs/.MainActivity
```

Expected initial app state:

- state reaches `INITIALIZED`
- default ASR model is `zipformer/precompiled_qnn_onnx`
- default punctuation model is `vietnamese-punc-cap-denorm-v1 (precompiled qnn onnx)`
- runtime lane summary mentions `AI Hub precompiled lane`

If you can interact with the device UI, pressing `TEST SAMPLE` should eventually end with:

- state `STOPPED`
- non-empty `Final Result`
- empty `Last error`

### 7. Prove the app is really using the NPU

Fastest current proof for the official lane:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037 -RunPrecompiledStrict
```

This runs the two strict precompiled device tests:

- `com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest`
- `com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest`

Then prove the real app flow:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.runtime.QnnOfficialPrecompiledLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

This smoke test is the authoritative "app runs on NPU" gate in this repo because it validates the actual Android activity and sample flow, not only isolated session creation.

## Phase A: Build model artifacts in `python-model-test`

Run these commands from the sibling `python-model-test/` repo.

### A1. Build or refresh CPU reference bundles

VPCD:

```bash
python -m tools.bundle_export \
  --project vpcd \
  --model-dir assets/vietnamese-punc-cap-denorm-v1 \
  --output-dir build/model_bundle/vpcd/vpcd_balanced \
  --asset-namespace models/punctuation/vpcd/vpcd_balanced \
  --model-variant vpcd_balanced
```

Zipformer FP32:

```bash
python -m tools.bundle_export \
  --project zipformer \
  --model-dir assets/zipformer \
  --output-dir build/model_bundle/zipformer/fp32 \
  --asset-namespace models/asr/zipformer/fp32 \
  --model-variant fp32
```

### A2. Prepare calibration data

If you use the shared VLSP subset flow:

```bash
python -m tools.extract_vlsp2020_calibration_subset \
  --dataset-root <VLSP_DATASET_ROOT> \
  --max-samples 24 \
  --output-dir build/calibration/vlsp2020
```

### A3. Quantize VPCD

```bash
python -m quantize \
  --project vpcd \
  --preset sd8g2_balanced \
  --calibration-text build/calibration/vlsp2020/vpcd_transcriptions.txt \
  --max-calibration-samples 24 \
  --output build/vpcd/vpcd_balanced.onnx
```

### A4. Build the fixed-shape VPCD candidate

```bash
python -m tools.prepare_vpcd_qnn_candidate \
  --source-bundle build/model_bundle/vpcd/vpcd_balanced \
  --output-dir build/model_bundle/vpcd/qnn_fixed_1024x128 \
  --encoder-sequence 1024 \
  --decoder-sequence 128
```

Then run QNN preflight:

```bash
python -m verify.qnn_preflight \
  --project vpcd \
  --bundle-dir build/model_bundle/vpcd/qnn_fixed_1024x128 \
  --output build/model_bundle/vpcd/qnn_fixed_1024x128/qnn_preflight_report.json
```

If preflight fails, stop and fix the model candidate before touching Android.

### A5. Quantize Zipformer into the QNN candidate bundle

```bash
python -m quantize \
  --project zipformer \
  --preset zipformer_sd8g2_balanced \
  --audio-manifest build/calibration/vlsp2020/zipformer_audio_manifest.txt \
  --output-root build/quantize/zipformer/qnn_u16u8 \
  --bundle-output-dir build/model_bundle/zipformer/qnn_u16u8 \
  --reference-bundle-dir build/model_bundle/zipformer/fp32 \
  --calibration-chunk-size 4
```

### A6. Verify bundles before Android sync

Use `verify.model_bundle` for:

- `vpcd_balanced`
- `qnn_fixed_1024x128`
- `zipformer/fp32`
- `zipformer/qnn_u16u8`

For the quantized Zipformer candidate, exact FP32 transcript parity is not required. The candidate must still be runnable, avoid `Decode error:`, and remain usable enough for device validation and benchmark work.

### A7. Materialize AI Hub precompiled Android bundles

If Step 5 deployment packages already exist, build the Android-ready precompiled lane without reopening AI Hub:

```bash
python -m aihub.android_bundle \
  --project all \
  --run-label 20260519-6pm \
  --repo-root . \
  --device-name "Samsung Galaxy S23 (Family)" \
  --qairt-version 2.45 \
  --overwrite
```

Expected outputs:

- `build/aihub/android_bundle/zipformer/20260519-6pm`
- `build/aihub/android_bundle/vpcd/20260519-6pm`

Each synthesized bundle keeps the stable Android-facing artifact roles, plus:

- compiled ONNX file in the expected role
- adjacent `model.bin`
- `io_contract.json`

This is the Phase 6 handoff boundary. It does not by itself prove QNN HTP execution on device.

## Phase B: Sync verified bundles into `BKMeeting`

Run these commands from `python-model-test/`.

VPCD baseline:

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant vpcd_balanced \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

VPCD fixed-shape candidate:

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant qnn_fixed_1024x128 \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

Zipformer FP32 baseline:

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant fp32 \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

Zipformer QNN candidate:

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant qnn_u16u8 \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

Zipformer precompiled AI Hub lane:

```bash
python -m tools.sync_android_bundle \
  --project zipformer \
  --variant precompiled_qnn_onnx \
  --source-bundle build/aihub/android_bundle/zipformer/20260519-6pm \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

VPCD precompiled AI Hub lane:

```bash
python -m tools.sync_android_bundle \
  --project vpcd \
  --variant precompiled_qnn_onnx \
  --source-bundle build/aihub/android_bundle/vpcd/20260519-6pm \
  --bkmeeting-root ../BKMeeting \
  --overwrite
```

## Phase C: Prepare the official Android QNN lane

Run these commands from `BKMeeting/`.

### C1. Run local preflight

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1
```

Expected result:

- official support libraries exist under `app/src/qnnOfficialArm64/minimal-jniLibs/arm64-v8a/`
- QAIRT Android runtime libs are present under `<QAIRT_ROOT>/lib/aarch64-android`
- build toolchain roots are discoverable even before the APKs exist

### C2. Build the app lane

```powershell
.\gradlew.bat :app:assembleQnnOfficialArm64Debug :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

### C3. Re-run preflight with built-artifact checks

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
```

Expected result:

- `QNN_OFFICIAL_ARM64_APK` passes
- `QNN_OFFICIAL_ARM64_ANDROID_TEST_APK` passes

### C4. Confirm provider options include the backend library

For this repo's Android bring-up, QNN provider options must include `backend_path`.

The current working policy is:

- `QNN_HTP` -> `backend_path = libQnnHtp.so`
- `QNN_CPU` -> `backend_path = libQnnCpu.so`

This matches the current ONNX Runtime QNN provider expectation and avoids the earlier runtime failure:

- `QNNExecutionProvider: No backend path provided.`

## Phase D: Verify locally before touching a device

```powershell
.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:testQnnOfficialArm64DebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64Debug --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Do not spend cloud-device time until `verifyQnnRuntimePackageInputs` passes.

Success conditions for readiness:

- official support-library inventory is complete
- `onnxruntime-android-qnn` and `qnn-runtime` resolve through Gradle
- local baseline build and test tasks pass
- `qnnOfficialArm64` app and test APKs are built
- precompiled AI Hub bundles still package `model.bin` beside the compiled ONNX file
- Android runtime can resolve `io_contract.json` from the staged local bundle

Before opening QDC, also keep the emulator smoke baseline green:

```bash
adb install -r app/build/outputs/apk/cpuCompat/debug/app-cpuCompat-debug.apk
adb install -r app/build/outputs/apk/androidTest/cpuCompat/debug/app-cpuCompat-debug-androidTest.apk
adb shell am instrument -w -r \
  -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

This confirms:

- emulator path uses the maintained `cpuCompat` surface
- translated `arm64-v8a` is not misclassified as a QNN lane
- `Test Sample` runs end-to-end on emulator before Snapdragon-only work begins
- on this host, trust instrumentation/UI-state evidence over raw `adb input tap` or `screenrecord`
  - the current headless Pixel 8 emulator can expose the view hierarchy while still reporting the main window as non-touchable/non-visible to `dumpsys input`
  - use `com.navis.bkacs.runtime.CpuCompatLaneSmokeTest` as the authoritative local UI smoke gate here

## Phase E: Validate on a Snapdragon device

### E1. Open the QDC tunnel

Prefer the repo-owned script so the SSH flags and port-forward shape stay stable:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\open-qdc-adb-tunnel.ps1 `
  -PrivateKeyFile <PRIVATE_KEY_FILE> `
  -RemoteHost <QDC_SESSION_REMOTE_HOST> `
  -LocalAdbPort 15037
```

Equivalent raw SSH command if you need to debug outside the script:

```bash
ssh -i <PRIVATE_KEY_FILE> \
  -o IdentitiesOnly=yes \
  -o StrictHostKeyChecking=accept-new \
  -o ExitOnForwardFailure=yes \
  -L 15037:<QDC_SESSION_REMOTE_HOST>:5037 \
  -N sshtunnel@ssh.qdc.qualcomm.com
```

Notes:

- use a dedicated local port such as `15037` instead of `5037`
- `<QDC_SESSION_REMOTE_HOST>` changes per session
- if the key is rejected, fix the key file permissions first

### E2. Verify ADB sees the remote device

```bash
adb -H 127.0.0.1 -P 15037 devices -l
```

Optional sanity check:

```bash
adb -H 127.0.0.1 -P 15037 shell getprop ro.product.model
```

### E3. Install the app and test APK

Run local preflight first:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
```

Build if needed:

```powershell
.\gradlew.bat :app:assembleQnnOfficialArm64Debug :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Install:

```bash
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug.apk
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/androidTest/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug-androidTest.apk
```

If the install fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, uninstall the old packages once and retry:

```bash
adb -H 127.0.0.1 -P 15037 uninstall com.navis.bkacs
adb -H 127.0.0.1 -P 15037 uninstall com.navis.bkacs.test
```

### E3.1. Launch the app manually

```bash
adb -H 127.0.0.1 -P 15037 shell am start -n com.navis.bkacs/.MainActivity
```

When the lane is healthy, the app should show:

- `INITIALIZED`
- ASR default: `zipformer/precompiled_qnn_onnx`
- punctuation default: `vietnamese-punc-cap-denorm-v1 (precompiled qnn onnx)`
- runtime lane summary containing `AI Hub precompiled lane`

### E4. Prefer direct instrumentation over Gradle UTP

Fastest current NPU proof for the shipping lane:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037 -RunPrecompiledStrict
```

This is the shortest path to prove the official app lane can create strict QNN sessions for both precompiled models.

If you want the whole ladder with timestamped logs, use:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037
```

The script runs:

- direct QAIRT probe
- retained strict ASR and VPCD tests
- precompiled strict ASR and VPCD tests

You can narrow the run:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037 -RunProbeOnly
powershell -ExecutionPolicy Bypass -File .\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037 -RunRetainedStrict
powershell -ExecutionPolicy Bypass -File .\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037 -RunPrecompiledStrict
```

For the real app flow, use the smoke gate:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.runtime.QnnOfficialPrecompiledLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Treat this as the authoritative "BKMeeting app runs on NPU" proof on hosted devices, especially when direct UI interaction is inconvenient.

ASR strict HTP:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

VPCD strict HTP:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

ASR strict HTP for the AI Hub precompiled lane:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

VPCD strict HTP for the AI Hub precompiled lane:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Optional AUTO fallback reruns:

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e class com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e class com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

If the device is QNN-capable and AUTO mode truly selects QNN, rerun with:

```bash
-e qnn.auto.allowQnn true
```

BKMeeting now probes strict QNN first in AUTO mode. That means:

- if HTP device creation fails, AUTO should fall back to CPU and still pass without `qnn.auto.allowQnn=true`
- only use `qnn.auto.allowQnn=true` when diagnostics show real QNN selection after the strict probe succeeds

### E5. Interpret failures

- missing `addQnn(Map)`:
  - wrong AAR or wrong Java API surface
- `No backend path provided`:
  - QNN provider options are missing `backend_path`
- `UnsatisfiedLinkError`, `dlopen`, or missing `.so`:
  - native runtime package is incomplete
- backend or RPC load failure:
  - runtime is present, but the device image or backend environment is incomplete
- `QNN SetupBackend failed Failed to create device. Error: 14001`:
  - backend loading started, but HTP device creation failed with `QNN_DEVICE_ERROR_INVALID_CONFIG`
  - investigate hosted-device backend requirements, RPC dependencies, and provider options before changing model graphs
- unsupported op, data type, or shape:
  - model graph compatibility issue
- strict test pass:
  - capture diagnostics and update `docs/qnn/validation-log.md`

### E6. Use the direct HTP probe when ORT evidence is inconclusive

If strict ORT tests fail and you need to know whether the blocker is inside ORT or below it, use:

- `tools/qnn/qnn_htp_probe.cpp`

Suggested flow:

1. cross-compile the probe with the Android NDK
2. push the probe plus staged QAIRT `.so` files to `/data/local/tmp/qnn_probe`
3. run it with:

```bash
LD_LIBRARY_PATH=/data/local/tmp/qnn_probe/arm64-v8a:/data/local/tmp/qnn_probe \
  /system/bin/linker64 /data/local/tmp/qnn_probe/qnn_htp_probe
```

Windows-host reference build for the current frozen toolchain:

```powershell
$Clang = "<LLVM_CLANGXX>"
$Sysroot = "<ANDROID_NDK_ROOT>\toolchains\llvm\prebuilt\linux-x86_64\sysroot"
$ResourceDir = "<ANDROID_NDK_ROOT>\toolchains\llvm\prebuilt\linux-x86_64\lib\clang\17"
$QairtInclude = "<QAIRT_ROOT>\include"

New-Item -ItemType Directory -Force tools\qnn\build\arm64-v8a | Out-Null

& $Clang --target=aarch64-linux-android33 --sysroot=$Sysroot -std=c++17 -fPIE -fno-exceptions -fno-rtti `
  -I $QairtInclude -I "$QairtInclude\QNN" -I "$QairtInclude\QNN\HTP" `
  -c tools\qnn\qnn_htp_probe.cpp -o tools\qnn\build\arm64-v8a\qnn_htp_probe.o

& $Clang --target=aarch64-linux-android33 --sysroot=$Sysroot -resource-dir $ResourceDir `
  -L "$ResourceDir\lib\linux\aarch64" -fPIE -pie -fno-exceptions -fno-rtti -nostdlib++ -unwindlib=none `
  tools\qnn\build\arm64-v8a\qnn_htp_probe.o -ldl -o tools\qnn\build\arm64-v8a\qnn_htp_probe
```

Use this probe to answer a narrower question:

- can `QnnDevice_getPlatformInfo` succeed?
- can `QnnDevice_create` succeed at all on this device image?

If direct `QnnDevice_create` fails with `14001` for null config and basic HTP configs, treat that as an environment or compatibility blocker first. Do not jump straight to model graph changes.

## Promotion checklist

Do not claim Qualcomm NPU support is complete until all of these are recorded:

- strict ASR QNN HTP result on a real Snapdragon target
- strict VPCD QNN HTP result on a real Snapdragon target
- precompiled AI Hub lanes are integrated locally but still marked as staged unless the strict-device proof exists
- fallback still works when QNN is unavailable
- diagnostics clearly distinguish CPU vs QNN selection
- benchmark data supports the production decision

## Related docs

- `docs/qnn/android-qnn-official-migration.md`
- `docs/qnn/qualcomm-official-pipeline-options.md`
- `docs/architecture/overview.md`
- `docs/architecture/testing.md`
- `docs/qnn/validation-log.md`
- `modelassets/README.md`
