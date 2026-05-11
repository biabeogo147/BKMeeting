# QNN Runtime Package And Device Validation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Package a real QNN-enabled ONNX Runtime Android stack, prove BKMeeting's provider-aware runtime wiring on emulator/non-NPU fallback and physical Snapdragon HTP strict validation, then benchmark before any production promotion.

**Architecture:** Keep the current manifest-driven model bundle contract unchanged. Swap only the ONNX Runtime/QNN packaging layer first, then validate existing Java runtime scaffolding through AUTO fallback and strict HTP modes. Promote nothing by default until device proof and benchmark evidence are recorded.

**Tech Stack:** Android Java, Gradle/Kotlin DSL, ONNX Runtime Android custom AAR, ONNX Runtime QNN Execution Provider, Qualcomm AI Runtime / QNN SDK, ONNX Runtime Extensions, Android instrumentation tests, JUnit4, physical Snapdragon device validation.

---

## Current Starting Point

Completed as of 2026-05-10:

- `CPU_ONLY`, `AUTO_QNN_HTP_THEN_CPU`, `QNN_HTP_STRICT`, and `QNN_CPU_TEST` runtime modes exist.
- ASR and punctuation provider assignment exists.
- ASR and VPCD session managers create sessions through provider-aware options.
- AUTO mode can recreate CPU sessions if QNN setup fails.
- Strict mode sets `session.disable_cpu_ep_fallback = 1` for QNN-requested sessions.
- Runtime diagnostics are emitted by ASR and punctuation startup paths.
- VPCD fixed-shape candidate is staged in `modelassets` at `models/punctuation/vpcd/qnn_fixed_1024x128`.
- Zipformer `qnn_u16u8` no longer requires exact FP32 transcript parity; runnable/no-decode-error/non-empty transcript is the runtime gate before benchmark.

Still missing:

- strict no-CPU-fallback coverage for the selected ASR encoder path
- strict no-CPU-fallback coverage for the fixed-shape VPCD model session
- benchmark result and promotion decision

## Execution Checkpoint As Of 2026-05-11

### What is already done

- custom QNN-enabled ORT Android AAR is built, staged, and verified locally
- QNN native runtime libraries are staged and visible to Gradle
- BKMeeting is buildable with the staged runtime package
- the app is installable on a real Snapdragon device
- direct device instrumentation is working through the QDC SSH tunnel
- AUTO mode instrumentation is implemented for both:
  - ASR `zipformer/qnn_u16u8`
  - VPCD `qnn_fixed_1024x128`
- strict HTP instrumentation is implemented for both:
  - ASR encoder-first policy
  - VPCD fixed-shape model-session policy
- BKMeeting patched QNN provider options to include:
  - `backend_path = libQnnHtp.so`
  - `backend_path = libQnnCpu.so`

### What is now proven on a real Snapdragon device

- the app can be pushed to and run on a physical Snapdragon target
- the staged custom ORT/QNN runtime package loads on device far enough for ORT to enter QNN backend setup
- AUTO mode is runnable on the device and now reports CPU fallback truthfully when QNN strict probe fails
- the earlier packaging blocker is gone:
  - missing `SessionOptions.addQnn(Map)` is fixed
  - missing `backend_path` is fixed
  - the native crash caused by `No backend path provided.` is gone

### What is not proven yet

- successful HTP device creation on the hosted Snapdragon image
- strict ASR encoder session running fully on QNN HTP with CPU fallback disabled
- strict VPCD fixed-shape model session running fully on QNN HTP with CPU fallback disabled
- benchmark evidence that justifies any production promotion

### Current blocker classification

The remaining strict-device failures are no longer packaging failures, and they are not yet proven to be graph-coverage failures either.

Current strict failure on both ASR and VPCD:

```text
LoadBackend succeed
InitializeBackend succeed
QNN SetupBackend failed Failed to create device. Error: 14001
ORT_FAIL
This session contains graph nodes that are assigned to the default CPU EP,
but fallback to CPU EP has been explicitly disabled by the user.
```

Interpretation:

- QNN provider loading starts correctly
- native runtime packaging works
- HTP device creation fails before QNN can prove real graph ownership on this hosted device
- `14001` maps to `QNN_DEVICE_ERROR_INVALID_CONFIG`
- the strict CPU-EP error is downstream of the HTP device-creation failure
- a direct QAIRT probe outside ORT also reproduces the same `14001` failure
- the next phase is hosted-device backend and configuration investigation first, then graph coverage only if HTP device creation succeeds

## Task Status Snapshot

- Task 1 `Lock Runtime Build Inputs`
  - effectively completed for the current bring-up
- Task 2 `Build Or Obtain Custom QNN-Enabled ONNX Runtime Android AAR`
  - completed for the current bring-up
- Task 3 `Package Native QNN/HTP Libraries`
  - completed for the current bring-up
- Task 4 `Switch Gradle To Custom ORT Without Breaking CPU Mode`
  - completed for the current bring-up
- Task 5 `Add AUTO Fallback Instrumentation`
  - completed and validated on device
- Task 6 `Add Strict HTP Device Validation`
  - completed and validated up to the current hosted-device HTP creation blocker
- Task 7 onward
  - still active
  - should now focus on HTP device-creation failure classification, backend configuration, and only then graph coverage plus benchmark policy

## Next Execution Slice

The next slice should not spend more time on packaging unless new evidence says otherwise.

### Goal

Determine why QNN HTP device creation fails on the hosted Snapdragon image, then decide whether the fix belongs in:

- hosted-device runtime dependencies
- ORT/QNN provider-option tuning
- QAIRT compatibility assumptions
- or only after that, model graph preparation and selected component policy

### Concrete next steps

1. Confirm the hosted-device backend failure signal for both ASR and VPCD strict
   - rerun the strict tests with verbose ORT logging
   - preserve the shared evidence:
     - `LoadBackend succeed`
     - `InitializeBackend succeed`
     - `QNN SetupBackend failed Failed to create device. Error: 14001`

2. Validate the failure below ORT with the direct QAIRT probe
   - use `tools/qnn/qnn_htp_probe.cpp`
   - push the probe plus staged QAIRT libraries to the device
   - record:
     - `QnnDevice_getPlatformInfo`
     - `QnnDevice_create(null)`
     - `QnnDevice_create(platformInfo)`
     - `QnnDevice_create(soc)`
     - `QnnDevice_create(arch)`
     - `QnnDevice_create(signedPd=true/false)`

3. Validate the current provider-option and device-hint envelope
   - keep `backend_path`
   - test the current optional hints:
     - `soc_model`
     - `htp_arch`
     - `device_id`
   - note that the current hosted-device rerun still failed with `14001` even when those hints were provided

4. Check hosted-device runtime dependency assumptions
   - compare staged QAIRT library inventory against what the device image exposes
   - pay special attention to RPC bridge and system libraries
   - confirm whether the QDC Android image exposes HTP to app-level sessions in the same way as a local retail or dev board image

5. Keep AUTO mode as the practical runnable device path while strict work continues
   - BKMeeting now probes strict QNN first inside AUTO mode
   - if the probe fails, AUTO should report CPU fallback without needing `qnn.auto.allowQnn=true`
   - only pass `qnn.auto.allowQnn=true` when diagnostics show real QNN selection after the strict probe succeeds

6. Only after HTP device creation succeeds, move to graph coverage and then benchmark work
   - compare CPU baseline vs AUTO QNN path
   - then make the production-mode decision:
     - CPU default
     - opt-in AUTO
     - or promoted AUTO

## Current Validation Status

Observed in the 2026-05-10 execution session:

- Local baseline verification already passed:
  - `.\gradlew.bat :app:testDebugUnitTest --no-daemon`
  - `.\gradlew.bat :app:assembleDebug --no-daemon`
  - `.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon`
- Cloud-hosted Snapdragon device access was proven through Qualcomm Device Cloud SSH tunnel plus ADB remote host mode.
- APK install on physical Snapdragon succeeded for both:
  - `app-debug.apk`
  - `app-debug-androidTest.apk`
- Physical-device AUTO fallback validation already passed through direct instrumentation:
  - `com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest`
  - `com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest`
- The VPCD device run exposed and then validated a real bugfix in the fixed-shape CPU fallback path:
  - `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
  - `app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java`
- Physical-device strict validation currently fails at the expected runtime packaging gate:
  - `com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest`
  - failure reason: the current Maven `onnxruntime-android:1.19.2` path does not expose `OrtSession.SessionOptions.addQnn(Map<String, String>)`

Interpretation:

- The BKMeeting Android runtime scaffolding is now proven on real Snapdragon hardware for CPU and AUTO fallback behavior.
- The remaining work is no longer "make Android runtime logic work". The remaining work is "stage the correct custom ORT/QNN runtime artifacts and rerun strict HTP validation".
- Do not spend time reworking ASR/VPCD runtime wiring unless the custom AAR or native library bring-up exposes a new adapter mismatch.

Local runtime-package checkpoint completed after the original cloud session:

- vendored ORT source used for the current package: `third_party/onnxruntime-v1.17.1`
- ORT commit used for the current package: `8f5c79cb63f09ef1302e85081093a3fe4da1bc7d`
- QAIRT SDK used for the current package: `2.46.0.260424`
- exploratory Windows-host NDK used for the first successful package build: `r30-beta1`
- maintained helper-script baseline for future rebuilds: Windows-host `r26c`
- repo-local helper scripts now exist:
  - `tools/qnn/build-ort-android-qnn.ps1`
  - `tools/qnn/package-ort-android-qnn-aar.ps1`
  - `tools/qnn/stage-qairt-runtime.ps1`
- staged AAR:
  - `app/libs/onnxruntime-release.aar`
  - SHA256: `DBCD1A3FA5AA88AEFDBFB24B59C49AEDFB95800978FAFB1D1252E2CE74CCE62E`
  - embedded libs:
    - `jni/arm64-v8a/libonnxruntime.so`
    - `jni/arm64-v8a/libonnxruntime4j_jni.so`
  - Java API proof:
    - `OrtProvider.QNN`
    - `OrtSession.SessionOptions.addQnn(Map<String, String>)`
- staged QAIRT runtime libs under `app/src/main/jniLibs/arm64-v8a/`: `15`
- current verifier state:
  - `.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon` => pass
  - `.\gradlew.bat :app:testDebugUnitTest --no-daemon` => pass
  - `.\gradlew.bat :app:assembleDebug --no-daemon` => pass
  - `.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon` => pass
- caveat to watch on the next device rerun:
  - QAIRT staging did not provide `libcdsprpc.so`, but QNN binaries contain `libcdsprpc.so` strings, so strict HTP may still depend on a device-provided RPC bridge or an extra staged library

Observed on the 2026-05-11 Snapdragon rerun after the backend-path fix:

- BKMeeting patched `QnnProviderOptions` to add:
  - `backend_path = libQnnHtp.so` for `QNN_HTP`
  - `backend_path = libQnnCpu.so` for `QNN_CPU`
- the original native crash after `QNNExecutionProvider: No backend path provided.` is gone
- `QnnHtpStrictDeviceTest` now fails cleanly with:
  - `ORT_FAIL`
  - `This session contains graph nodes that are assigned to the default CPU EP, but fallback to CPU EP has been explicitly disabled by the user.`
- `VpcdQnnHtpStrictDeviceTest` now fails with the same strict CPU-assignment error
- logcat for both strict tests shows:
  - `LoadBackend succeed`
  - `InitializeBackend succeed`
  - `QNN SetupBackend failed Failed to create device. Error: 14001`
- staged QAIRT headers map `14001` to:
  - `QNN_DEVICE_ERROR_INVALID_CONFIG`

Interpretation:

- QNN runtime packaging and provider registration are now working on device
- the hosted-device blocker is currently HTP device creation invalid config, not yet proven graph coverage

Observed on the 2026-05-11 hosted-device rerun after the AUTO truthfulness patch:

- BKMeeting now probes strict QNN before accepting AUTO QNN selection in:
  - `app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
  - `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`
- `QnnRuntimeFallbackInstrumentationTest` now passes on the Snapdragon target without `qnn.auto.allowQnn=true`
- `VpcdQnnRuntimeFallbackInstrumentationTest` also passes without `qnn.auto.allowQnn=true`

Interpretation:

- the earlier AUTO "QNN success" result on this hosted device was a false positive caused by silent CPU fallback
- runtime diagnostics are now truthful for AUTO mode on this device
- the current cloud-hosted device still does not prove real HTP execution

Observed on the 2026-05-11 direct QAIRT probe rerun:

- `tools/qnn/qnn_htp_probe.cpp` was cross-compiled and run directly on the hosted device
- `QnnDevice_getPlatformInfo` succeeded and reported:
  - `socModel=36`
  - `arch=69`
  - `signedPdSupport=true`
  - `vtcmSizeMb=8`
- every tested `QnnDevice_create(...)` variant still failed with:
  - `QNN_DEVICE_ERROR_INVALID_CONFIG`

Interpretation:

- the hosted-device blocker reproduces below ORT
- the remaining issue is not currently attributable to BKMeeting runtime wiring

## Model Targets

ASR:

```text
model namespace: models/asr/zipformer/qnn_u16u8
AUTO policy: encoder QNN HTP first, decoder CPU, joiner CPU
STRICT policy: first prove encoder QNN HTP; optionally attempt full QNN HTP later
acceptance: no Decode error, non-empty/usable transcript, diagnostics visible
```

VPCD:

```text
model namespace: models/punctuation/vpcd/qnn_fixed_1024x128
asset pack: modelassets
AUTO policy: model.mobile.onnx QNN HTP, tokenizer.encode/decode CPU
STRICT policy: model.mobile.onnx QNN HTP with ORT CPU fallback disabled
acceptance: golden samples complete, diagnostics show model QNN HTP and tokenizers CPU
```

CPU fallback baseline:

```text
ASR baseline: models/asr/zipformer/fp32
VPCD baseline: models/punctuation/vpcd/vpcd_balanced
```

## Task 1: Lock Runtime Build Inputs

**Files:**

- Modify: `docs/qnn/playbook.md`
- Modify: `docs/qnn/validation-log.md`
- Optional create: `app/libs/README.md` update if artifact naming changes

- [ ] **Step 1: Record exact ONNX Runtime source version**

Add:

```text
ORT source: <tag-or-commit>
ORT build host: <Windows/Linux + version>
```

Expected: no future ambiguity about which ORT produced the AAR.

- [ ] **Step 2: Record exact Qualcomm/QNN SDK version**

Add:

```text
QNN/QAIRT SDK version: <version>
QNN SDK path: <local path or redacted path>
Redistribution policy: <commit allowed | local-only>
```

Expected: build inputs are reproducible without checking private SDK files into git.

- [ ] **Step 3: Record Android toolchain**

Add:

```text
Android SDK path: <path>
Android NDK path: <path>
Android API level: <api>
Target ABI: arm64-v8a
```

Expected: ORT Android build command can be copied and run.

- [ ] **Step 4: Run documentation-only check**

```powershell
git diff --check
```

Expected: exit code `0`.

## Task 2: Build Or Obtain Custom QNN-Enabled ONNX Runtime Android AAR

**Files:**

- Create/copy: `app/libs/<custom-onnxruntime-qnn>.aar`
- Modify: `app/libs/README.md`
- Modify: `docs/qnn/playbook.md`
- Modify: `docs/qnn/validation-log.md`

- [ ] **Step 1: Build ORT Android with QNN**

Reference command:

```powershell
.\build.bat --build_shared_lib --android --config Release --parallel `
  --use_qnn static_lib `
  --qnn_home <QNN_SDK_PATH> `
  --android_sdk_path <ANDROID_SDK_PATH> `
  --android_ndk_path <ANDROID_NDK_PATH> `
  --android_abi arm64-v8a `
  --android_api <ANDROID_API_LEVEL> `
  --cmake_generator Ninja `
  --build_dir build\Android
```

Expected: a QNN-enabled Android AAR is produced.

- [ ] **Step 2: Copy the AAR into BKMeeting**

```powershell
Copy-Item <ORT_BUILD_OUTPUT_AAR> app\libs\
```

Expected: `app/libs/` contains exactly one custom ORT QNN AAR intended for this validation pass.

- [ ] **Step 3: Document the AAR identity**

Record:

```text
AAR filename: <name>
AAR SHA256: <hash>
ORT source: <tag-or-commit>
QNN SDK: <version>
```

Expected: validation notes can prove which runtime was tested.

- [ ] **Step 4: Verify Java API exposes QNN registration**

Run a small API check using the selected AAR:

```powershell
javap -classpath app\libs\<custom-onnxruntime-qnn>.aar ai.onnxruntime.OrtSession$SessionOptions
```

If `javap` cannot read the AAR directly, extract `classes.jar` first and run `javap` on it.

Expected: `addQnn(java.util.Map...)` or compatible QNN registration method is visible. If not, stop and adapt `DefaultOrtSessionOptionsConfigurer` before continuing.

### Task 2 Runbook: Artifact Staging Checklist

Use this checklist before claiming the repo is ready for strict QNN validation:

- [ ] `app/libs/` contains exactly one custom `onnxruntime*.aar`
- [ ] that AAR is not `onnxruntime-extensions-android*.aar`
- [ ] `app/src/main/jniLibs/arm64-v8a/` contains the required QNN runtime `.so` files
- [ ] `.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon` reports:
  - custom ORT AAR count = `1`
  - native QNN lib count > `0`
  - `Ready for custom runtime validation: true`
- [ ] `.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon` passes

Reference staging paths already wired in Gradle:

- custom ORT AAR discovery: `app/build.gradle.kts`
- native library discovery path: `app/src/main/jniLibs/arm64-v8a/`

Recommended copy commands:

```powershell
Copy-Item "<AAR_PATH>" "app\libs\"
New-Item -ItemType Directory -Force "app\src\main\jniLibs\arm64-v8a" | Out-Null
Copy-Item "<QNN_LIB_DIR>\*.so" "app\src\main\jniLibs\arm64-v8a\"
```

Recommended metadata capture:

```text
AAR filename:
AAR SHA256:
ORT source tag/commit:
QNN SDK version:
QNN SDK source path:
native lib filename:
native lib SHA256:
redistribution policy:
```

## Task 3: Package Native QNN/HTP Libraries

**Files:**

- Create/modify: `app/src/main/jniLibs/arm64-v8a/`
- Modify: `docs/qnn/playbook.md`
- Modify: `docs/qnn/validation-log.md`

- [ ] **Step 1: Inventory required native libraries**

Record every library that will be loaded by the custom ORT/QNN stack, for example:

```text
libonnxruntime.so
libQnnHtp.so
libQnnSystem.so
libQnnHtpPrepare.so
libQnnHtpV*.so
libcdsprpc.so
```

Expected: each library has source path, target path, SHA256, and redistribution note.

- [ ] **Step 2: Copy redistributable libraries**

```powershell
New-Item -ItemType Directory -Force app\src\main\jniLibs\arm64-v8a
Copy-Item <LIB_PATH> app\src\main\jniLibs\arm64-v8a\
```

Expected: all allowed runtime libraries are under the Android `arm64-v8a` packaging path.

- [ ] **Step 3: Keep restricted libraries outside git if required**

If a Qualcomm library cannot be committed, document:

```text
local-only library: <name>
expected local path: <path>
copy command: <command>
reason: license/restriction
```

Expected: the repo docs explain how to reconstruct the local validation environment without leaking restricted binaries.

## Task 4: Switch Gradle To Custom ORT Without Breaking CPU Mode

**Files:**

- Modify: `app/build.gradle.kts`
- Modify: `app/libs/README.md`
- Test: existing Android unit tests

- [ ] **Step 1: Replace Maven ORT dependency**

Change:

```kotlin
implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
```

to a local AAR dependency pattern matching the selected artifact, for example:

```kotlin
implementation(files("libs/<custom-onnxruntime-qnn>.aar"))
```

Expected: Gradle resolves the custom AAR and no longer pulls Maven ORT Android for app runtime.

- [ ] **Step 2: Keep ORT Extensions dependency**

Keep:

```kotlin
implementation("com.microsoft.onnxruntime:onnxruntime-extensions-android:0.13.0")
```

Expected: VPCD tokenizer sessions still have ORT Extensions available.

- [ ] **Step 3: Run CPU-only unit/build verification**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Expected: all pass before any device QNN claim. If CPU mode breaks, stop and fix packaging or dependency conflicts first.

## Task 5: Add AUTO Fallback Instrumentation

**Files:**

- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnRuntimeFallbackInstrumentationTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnRuntimeFallbackInstrumentationTest.java`
- Modify if needed: `app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Modify if needed: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationBundleGoldenOutputTest.java`
- Modify: `docs/qnn/validation-log.md`

- [ ] **Step 1: Write ASR AUTO fallback test**

Test setup:

```java
RuntimeConfig runtime = new RuntimeConfig(
        ExecutionMode.AUTO_QNN_HTP_THEN_CPU,
        "htp",
        "balanced",
        false
);
```

Use model:

```text
models/asr/zipformer/qnn_u16u8
```

Expected on emulator/non-NPU target: session creation either selects QNN if available or falls back to CPU with non-empty `fallbackReason`; decode must not return `Decode error:` and transcript must be non-empty.

- [ ] **Step 2: Write VPCD AUTO fallback test**

Use model:

```text
models/punctuation/vpcd/qnn_fixed_1024x128
```

Expected on emulator/non-NPU target: punctuation model session either selects QNN if available or falls back to CPU with non-empty `fallbackReason`; tokenizer provider remains CPU; golden sample output remains acceptable.

- [ ] **Step 3: Run fallback instrumentation**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest --no-daemon
```

Expected: tests pass on emulator/non-NPU hardware through CPU fallback.

- [ ] **Step 4: Record fallback result**

Update `docs/qnn/validation-log.md` with:

```text
AUTO fallback device:
ASR requested/selected:
VPCD requested/selected:
fallback reason:
```

Expected: fallback is visible and reproducible.

## Task 6: Add Physical Snapdragon Strict HTP Validation

**Files:**

- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnHtpStrictDeviceTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnHtpStrictDeviceTest.java`
- Modify: `docs/qnn/validation-log.md`

- [ ] **Step 1: Add opt-in guard**

Skip strict tests unless:

```text
qnn.htp.required=true
```

Expected: CI/emulator runs do not fail accidentally.

- [ ] **Step 2: Write Zipformer encoder strict test**

Runtime:

```java
RuntimeConfig runtime = new RuntimeConfig(
        ExecutionMode.QNN_HTP_STRICT,
        "htp",
        "balanced",
        false
);
```

Expected on supported Snapdragon target: encoder QNN HTP session creation succeeds with ORT CPU fallback disabled; decoder/joiner remain CPU for the first strict slice unless full-offload is explicitly being tested.

- [ ] **Step 3: Write VPCD model strict test**

Runtime:

```java
RuntimeConfig runtime = new RuntimeConfig(
        ExecutionMode.QNN_HTP_STRICT,
        "htp",
        "balanced",
        false
);
```

Expected on supported Snapdragon target: `model.mobile.onnx` QNN HTP session creation succeeds with CPU fallback disabled; tokenizer sessions remain CPU.

- [ ] **Step 4: Run strict tests on physical device**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true --no-daemon
```

Expected: pass only if QNN HTP session policy is actually covered. If it fails, record the exact provider/graph/runtime blocker.

### Task 6 Runbook: Qualcomm Device Cloud SSH Tunnel And ADB

Use this runbook for physical-device validation sessions. The remote host value changes per QDC session, so do not hard-code it in repo docs outside this section.

#### Preferred topology

Use a dedicated local port such as `15037` for the forwarded ADB server instead of `5037`. This avoids collisions with a local desktop ADB server.

#### Terminal A: keep the SSH tunnel alive

```powershell
ssh -i "<PRIVATE_KEY_FILE>" `
  -o IdentitiesOnly=yes `
  -o StrictHostKeyChecking=accept-new `
  -o ExitOnForwardFailure=yes `
  -L 15037:<QDC_SESSION_REMOTE_HOST>:5037 `
  -N sshtunnel@ssh.qdc.qualcomm.com
```

Replace:

```text
<QDC_SESSION_REMOTE_HOST>
```

with the per-session host shown by Qualcomm Device Cloud, for example:

```text
sa586773.sa.svc.cluster.local
```

Keep this terminal open for the entire validation run.

If the SSH key file is rejected on Windows, fix permissions before retrying. A private key error is separate from ADB or device readiness.

#### Terminal B: verify the remote device is visible

```powershell
adb -H 127.0.0.1 -P 15037 devices -l
```

Expected:

- a real device serial is listed
- the model is visible, for example `Taro for arm64`

Optional sanity check:

```powershell
adb -H 127.0.0.1 -P 15037 shell getprop ro.product.model
```

#### Build artifacts before install

```powershell
cd BKMeeting
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

#### Install APKs through the tunnel

```powershell
adb -H 127.0.0.1 -P 15037 install -r app\build\outputs\apk\debug\app-debug.apk
adb -H 127.0.0.1 -P 15037 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
```

#### Prefer direct instrumentation over Gradle UTP

The 2026-05-10 cloud-device session showed that direct `adb shell am instrument` is more reliable than Gradle UTP for this environment. Use Gradle `connectedDebugAndroidTest` only if direct instrumentation is unavailable or if a later session proves UTP stable.

Run ASR strict test:

```powershell
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r -e qnn.htp.required true -e class com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Run VPCD strict test:

```powershell
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r -e qnn.htp.required true -e class com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Optional AUTO fallback reruns on physical device:

```powershell
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r -e class com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r -e class com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

#### Result interpretation checklist

- `addQnn(Map...)` missing:
  - wrong AAR or wrong Java API surface
- `UnsatisfiedLinkError`, `dlopen`, or missing `.so`:
  - native runtime package incomplete
- backend/HTP init failure:
  - QNN runtime present, but backend or device environment not ready
- unsupported op/data type/shape:
  - model graph compatibility issue, not packaging
- strict test pass:
  - capture diagnostics and update `docs/qnn/validation-log.md` immediately

## Task 7: Debug Strict HTP Failures By Category

**Files:**

- Modify: `docs/qnn/validation-log.md`
- Modify if needed: `app/src/main/java/com/navis/bkacs/runtime/DefaultOrtSessionOptionsConfigurer.java`
- Modify if needed: `app/src/main/java/com/navis/bkacs/runtime/QnnProviderOptions.java`
- Modify if needed: model bundle docs only after confirming model-side blocker

- [ ] **Step 1: Classify provider registration failures**

Look for:

```text
missing addQnn API
native library load failure
provider not found
invalid provider option
```

Expected: failure is assigned to runtime packaging or Java adapter, not guessed.

- [ ] **Step 2: Classify HTP backend failures**

Look for:

```text
backend_type rejected
HTP device unavailable
RPC/CDSP library issue
SoC unsupported
```

Expected: failure points to device/runtime environment.

- [ ] **Step 3: Classify graph support failures**

Look for:

```text
unsupported op
unsupported data type
dynamic shape rejected
initializer/layout issue
```

Expected: failure points to a specific model component and can be sent back to Python export/quantization work.

- [ ] **Step 4: Preserve fallback discipline**

For every failure:

```text
STRICT: fail loudly, no CPU retry.
AUTO: recreate CPU session and record fallbackReason.
```

Expected: no silent CPU success is treated as NPU proof.

## Task 8: Benchmark QNN Candidates

**Files:**

- Optional create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/ZipformerQnnBenchmarkTest.java`
- Optional create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnBenchmarkTest.java`
- Modify: `docs/qnn/validation-log.md`

- [ ] **Step 1: Define benchmark modes**

Measure:

```text
zipformer/fp32 CPU
zipformer/qnn_u16u8 CPU
zipformer/qnn_u16u8 encoder QNN HTP + decoder/joiner CPU
zipformer/qnn_u16u8 full QNN HTP if strict encoder-only passes
models/punctuation/vpcd/vpcd_balanced CPU
models/punctuation/vpcd/qnn_fixed_1024x128 CPU
models/punctuation/vpcd/qnn_fixed_1024x128 model QNN HTP + tokenizer CPU
```

Expected: benchmark can compare CPU and QNN fairly per model family.

- [ ] **Step 2: Collect timing metrics**

Record:

```text
session creation time
cold inference time
warm inference time
5+ warm iterations
selected runtime diagnostics
fallback reason if any
```

Expected: results show whether QNN improves actual app-level latency.

- [ ] **Step 3: Split VPCD tokenizer and model timing**

Record:

```text
tokenizer.encode CPU time
model.mobile.onnx time
tokenizer.decode CPU time
total punctuation time
```

Expected: VPCD decision is not based only on model session speed if tokenizer dominates.

## Task 9: Decide Production Policy

**Files:**

- Modify: `docs/qnn/validation-log.md`
- Modify: `README.md`
- Modify: `modelassets/README.md`
- Modify if needed: app runtime defaults/config assets

- [ ] **Step 1: Choose one decision per model family**

Write exactly one:

```text
Decision: keep CPU default; QNN path remains experimental.
Decision: expose AUTO_QNN_HTP_THEN_CPU as opt-in.
Decision: promote AUTO_QNN_HTP_THEN_CPU on supported devices.
```

Expected: ASR and VPCD can have different decisions.

- [ ] **Step 2: Document evidence**

For each model family, include:

```text
strict HTP result
AUTO fallback result
benchmark result
output acceptance result
known limitations
```

Expected: reader can understand why the decision was made.

- [ ] **Step 3: Run final verification**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Run physical tests too if QNN promotion is being claimed:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true --no-daemon
```

Expected: final verification matches the production decision being documented.

## Acceptance Criteria

- Custom QNN-enabled ORT Android AAR is documented with version and SHA256.
- Native QNN/HTP library inventory is documented with source, target, and redistribution status.
- App builds and unit tests pass with the custom ORT package in `CPU_ONLY`.
- AUTO QNN fallback passes on emulator or non-NPU hardware for ASR and VPCD.
- `QNN_HTP_STRICT` fails loudly when QNN cannot cover the requested component policy.
- Physical Snapdragon strict validation records pass/fail for Zipformer encoder QNN HTP.
- Physical Snapdragon strict validation records pass/fail for VPCD fixed-shape model-session QNN HTP.
- Zipformer quantized acceptance remains runnable/no-decode-error/non-empty transcript before benchmark; exact FP32 transcript parity is not required.
- VPCD tokenizer graphs remain CPU in the first slice.
- Benchmark data exists before any QNN mode is promoted.
- Docs state CPU default, opt-in AUTO, or promoted AUTO decision separately for ASR and VPCD.

## Recommended Execution Order

1. Lock runtime build inputs and SDK/toolchain versions.
2. Build or obtain the custom QNN-enabled ORT Android AAR.
3. Package native QNN/HTP libraries.
4. Switch Gradle to the custom ORT package and prove `CPU_ONLY` still works.
5. Add and run AUTO fallback instrumentation.
6. Add and run strict HTP instrumentation on a physical Snapdragon target.
7. Debug any strict HTP failure by category.
8. Benchmark only after strict validation is understood.
9. Decide production policy per model family.
