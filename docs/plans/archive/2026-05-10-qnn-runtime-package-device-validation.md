# QNN Runtime Package And Device Validation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prove real Qualcomm NPU execution for BKMeeting on a Snapdragon target with a reproducible local build, SSH/QDC session, direct QAIRT probe, strict ORT validation, and clear pass/fail evidence for both retained QDQ lanes and the new AI Hub precompiled lanes.

**Architecture:** Treat device validation as a gated ladder, not a single monolithic rerun. First freeze local artifacts and automate the session setup so build, SSH tunnel, ADB, install, and log capture are predictable. Then prove the environment below ORT with the direct QAIRT probe, prove app-level strict HTP on the retained QDQ lanes, and only then validate the AI Hub precompiled lanes. If the direct probe still fails with `14001`, stop changing app logic and switch target image/device before spending more session time.

**Tech Stack:** Android Java, Gradle/Kotlin DSL, ONNX Runtime Android custom AAR, ONNX Runtime QNN EP, Qualcomm AI Runtime / QNN SDK, QAIRT direct probe, Android instrumentation tests, PowerShell helper scripts, SSH, ADB, Qualcomm Device Cloud.

---

## Current Starting Point

True as of 2026-05-21:

- Phase 5.6 local dual-target bring-up is complete:
  - maintained packaging surfaces:
    - `cpuCompat`
    - `qnnArm64`
  - emulator-safe smoke path is now explicit:
    - `app-cpuCompat-debug.apk`
    - `app-cpuCompat-debug-androidTest.apk`
    - `com.navis.bkacs.runtime.CpuCompatLaneSmokeTest`
  - the app now classifies translated `arm64-v8a` on `x86_64` emulator as the CPU-safe lane rather than a false QNN candidate
  - emulator smoke proves the app can boot, auto-select `zipformer/fp32` plus `vpcd_balanced`, and complete `Test Sample` end-to-end before any Snapdragon/QDC session
- Phase 6 is complete:
  - `models/asr/zipformer/precompiled_qnn_onnx`
  - `models/punctuation/vpcd/precompiled_qnn_onnx`
  - `io_contract.json` is staged and parsed on Android
  - `model.bin` external data is staged beside the compiled ONNX file
- BKMeeting local verification is green with the new lanes present:
  - `:app:verifyQnnRuntimePackageInputs`
  - `:app:testDebugUnitTest`
  - `:app:assembleDebug`
  - `:app:assembleDebugAndroidTest`
  - `:app:bundleDebug`
- Local debug deploy must stay on the base APK path:
  - `:app:assembleDebug`, `:app:installDebug`, and debug instrumentation builds mirror `modelassets` into the base APK and do not attach the install-time asset pack
  - direct split install of `extractApksFromBundleForDebug/*.apk` is not a valid local-debug route once `modelassets-master.apk` grows past 2 GiB, because Android can fail with `INSTALL_PARSE_FAILED_NO_CERTIFICATES` and `APK Signature Scheme v3: integer overflow`
- The custom QNN-enabled ORT AAR and staged QAIRT runtime package already exist and have previously passed local packaging checks.
- Existing device validation already proved:
  - SSH tunnel plus remote-host ADB works against Qualcomm Device Cloud
  - APK and `androidTest` APK install can succeed on the hosted Snapdragon target
  - AUTO fallback behavior is truthful after the strict-probe patch
  - the old packaging blockers are gone:
    - missing `addQnn(Map<String, String>)`
    - missing `backend_path`
- Existing hosted-device blocker still exists:
  - `LoadBackend succeed`
  - `InitializeBackend succeed`
  - `QNN SetupBackend failed Failed to create device. Error: 14001`
  - direct QAIRT probe also reproduces `QNN_DEVICE_ERROR_INVALID_CONFIG`

## Scope Lock

In scope:

- make the local build/package/session workflow deterministic before opening a device session
- automate or script the most failure-prone SSH/QDC/ADB steps
- extend instrumentation coverage so the validation matrix includes:
  - retained QDQ lanes
  - AI Hub precompiled lanes
- use the direct QAIRT probe as a hard gate before interpreting ORT strict failures
- capture enough device evidence to decide whether the blocker is:
  - hosted image / device policy
  - QAIRT package mismatch
  - missing runtime dependency
  - ORT provider-option mismatch
  - model graph coverage
- benchmark only after at least one strict HTP path is proven real

Out of scope:

- reworking the shared Android bundle contract again
- reopening AI Hub compile flows
- re-quantizing models unless strict evidence points back to graph coverage
- claiming production promotion before strict-device proof exists

## Canonical Decisions

Lock these before execution:

- The validation ladder is:
  1. local preflight and build freeze
  2. SSH/QDC tunnel rehearsal
  3. direct QAIRT probe on target device/image
  4. strict HTP on retained QDQ lanes
  5. strict HTP on AI Hub precompiled lanes
  6. benchmark only after a real strict success
- Do not use AI Hub precompiled lanes as the first environment probe.
  - Use retained QDQ lanes first to separate environment failure from compiled-lane questions.
- If the direct QAIRT probe still fails with `14001`, stop app-level strict debugging on that target and switch image/device.
- Precompiled AI Hub lanes are part of the final validation matrix, but not the first environment gate.
- Before any QDC session, the build must already be warm and install-ready locally.
- Prefer direct `adb shell am instrument` over Gradle UTP for the hosted-device session.
- Log capture is mandatory for every strict rerun.

## Validation Matrix

### Tier 1: environment and runtime-package proof

- ASR retained lane:
  - `models/asr/zipformer/qnn_u16u8`
- punctuation retained lane:
  - `models/punctuation/vpcd/qnn_fixed_1024x128`

Purpose:

- prove the ORT/QNN stack can create real HTP sessions on this target at all

### Tier 2: AI Hub precompiled lane proof

- ASR precompiled lane:
  - `models/asr/zipformer/precompiled_qnn_onnx`
- punctuation precompiled lane:
  - `models/punctuation/vpcd/precompiled_qnn_onnx`

Purpose:

- prove the Qualcomm-official precompiled ONNX handoff actually runs on HTP inside the app

## Planned File Map

### Session automation

- Create: `bkmeeting/tools/qnn/check-local-qnn-prereqs.ps1`
- Create: `bkmeeting/tools/qnn/open-qdc-adb-tunnel.ps1`
- Create: `bkmeeting/tools/qnn/run-qnn-device-validation.ps1`
- Modify if needed: `bkmeeting/tools/qnn/qnn_htp_probe.cpp`

### Instrumentation surface

- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/runtime/QnnInstrumentationTestSupport.java`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnHtpStrictDeviceTest.java`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnHtpStrictDeviceTest.java`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnRuntimeFallbackInstrumentationTest.java`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnRuntimeFallbackInstrumentationTest.java`
- Create if clearer than parameterizing:
  - `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/runtime/AiHubZipformerQnnHtpStrictDeviceTest.java`
  - `bkmeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/AiHubVpcdQnnHtpStrictDeviceTest.java`

### Docs and evidence

- Modify: `bkmeeting/docs/qnn/validation-log.md`
- Modify: `bkmeeting/docs/qnn/playbook.md`
- Modify if needed: `bkmeeting/README.md`

## Success Gates

Do not call this final phase complete until all of these are true:

- local preflight script can confirm:
  - required tools exist
  - expected SDK/env vars exist
  - expected APK outputs exist or can be built
  - expected ORT/QNN artifacts are staged
- QDC SSH tunnel can be opened from a single script with explicit parameters and predictable local port selection
- direct QAIRT probe is rerun and recorded on the chosen target
- if the chosen target still fails `QnnDevice_create(...)`, the plan records a conscious pivot to a different image/device instead of more blind app changes
- at least one strict HTP app path is attempted after a healthy or reclassified probe result
- retained QDQ strict status is recorded separately from AI Hub precompiled strict status
- if a strict app path passes, diagnostics and logs prove QNN HTP rather than silent CPU fallback
- benchmark work only starts after a real strict success

## Task 1: Freeze The Exact Validation Inputs

**Files:**

- Modify: `bkmeeting/docs/qnn/validation-log.md`
- Modify: `bkmeeting/docs/qnn/playbook.md`

- [ ] **Step 1: Record the exact runtime-package identity**

Capture and pin:

```text
ORT commit:
ORT AAR SHA256:
QAIRT version:
QAIRT library inventory:
Android SDK root:
Android NDK root:
Java runtime version:
ADB version:
```

- [ ] **Step 2: Record the exact bundle lanes that will be validated**

Capture four namespaces explicitly:

```text
models/asr/zipformer/qnn_u16u8
models/punctuation/vpcd/qnn_fixed_1024x128
models/asr/zipformer/precompiled_qnn_onnx
models/punctuation/vpcd/precompiled_qnn_onnx
```

- [ ] **Step 3: Record the target order**

Write the chosen ladder into the docs:

```text
probe -> retained strict -> precompiled strict -> benchmark
```

- [ ] **Step 4: Run a documentation-only sanity check**

Run:

```powershell
git diff --check
```

Expected: no whitespace or merge-marker issues in the updated docs.

## Task 2: Add Local Preflight Automation Before Any Device Session

**Files:**

- Create: `bkmeeting/tools/qnn/check-local-qnn-prereqs.ps1`
- Modify: `bkmeeting/docs/qnn/playbook.md`

- [ ] **Step 1: Write a failing script-level smoke check**

Expected checks:

- `ssh` available
- `adb` available
- `java` available
- `ANDROID_SDK_ROOT` or `ANDROID_HOME`
- `ANDROID_NDK_ROOT`
- `QNN_SDK_ROOT` or `QAIRT_ROOT`
- `app/libs/onnxruntime-release.aar` exists
- `app/src/main/jniLibs/arm64-v8a/` contains QNN libs

- [ ] **Step 2: Run the preflight script and confirm it fails on one intentionally missing input**

Run:

```powershell
.\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
```

Expected: clear failure message naming the missing tool/env/artifact.

- [ ] **Step 3: Implement the preflight script**

Script requirements:

- no secrets baked in
- explicit non-zero exit on missing prerequisites
- optional `-RequireBuiltArtifacts`
- optional `-PrintPathsOnly`
- print one short summary block at the end

- [ ] **Step 4: Re-run until it passes**

Run:

```powershell
.\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
```

Expected: pass before any QDC session is opened.

## Task 3: Add QDC Tunnel And Device-Session Helper Scripts

**Files:**

- Create: `bkmeeting/tools/qnn/open-qdc-adb-tunnel.ps1`
- Create: `bkmeeting/tools/qnn/run-qnn-device-validation.ps1`
- Modify: `bkmeeting/docs/qnn/playbook.md`

- [ ] **Step 1: Script the SSH tunnel command**

`open-qdc-adb-tunnel.ps1` should accept:

```text
-PrivateKeyFile
-RemoteHost
-LocalAdbPort
-SshUser (default: sshtunnel)
```

Requirements:

- use `-o ExitOnForwardFailure=yes`
- use a dedicated local ADB port such as `15037`
- print the exact `adb -H 127.0.0.1 -P <port> devices -l` command after startup

- [ ] **Step 2: Script the device-validation driver**

`run-qnn-device-validation.ps1` should accept:

```text
-AdbPort
-SkipInstall
-RunProbeOnly
-RunRetainedStrict
-RunPrecompiledStrict
-RunAutoFallback
-LogRoot
```

Requirements:

- install APKs unless `-SkipInstall`
- run direct `adb shell am instrument`
- capture stdout/stderr into one timestamped log root
- fail fast if `adb devices -l` does not show a device

- [ ] **Step 3: Rehearse both scripts without spending device time**

Runs:

```powershell
.\tools\qnn\open-qdc-adb-tunnel.ps1 -WhatIf
.\tools\qnn\run-qnn-device-validation.ps1 -AdbPort 15037 -WhatIf
```

Expected: arguments, defaults, and printed commands are readable and complete.

## Task 4: Warm The Local Build And Artifact Outputs Before Device Time

**Files:**

- Modify if needed: `bkmeeting/docs/qnn/validation-log.md`

- [ ] **Step 1: Warm Gradle and build outputs locally**

Run:

```powershell
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Expected: all pass before the QDC session starts.

- [ ] **Step 2: Confirm the exact installable artifacts exist**

Check:

```text
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

- [ ] **Step 3: Build or confirm the direct QAIRT probe binary**

Either produce it fresh or verify the last known-good build path is still valid.

Expected: one deterministic probe binary is ready before any device session starts.

- [ ] **Step 4: Save the local checkpoint in the validation log**

Record:

```text
local preflight pass
local build pass
probe binary path
apk paths
```

## Task 5: Extend The Instrumentation Matrix To Cover The Final Lanes

**Files:**

- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/runtime/QnnInstrumentationTestSupport.java`
- Modify or create: ASR strict/fallback instrumentation tests
- Modify or create: punctuation strict/fallback instrumentation tests

- [ ] **Step 1: Parameterize or split the model-config helpers**

Support both retained and precompiled lanes without editing the test class each time.

Expected helpers:

```text
zipformer retained
zipformer precompiled
vpcd retained
vpcd precompiled
```

- [ ] **Step 2: Keep retained-lane tests as the first environment gate**

Make sure the existing strict tests continue to target:

- `models/asr/zipformer/qnn_u16u8`
- `models/punctuation/vpcd/qnn_fixed_1024x128`

- [ ] **Step 3: Add precompiled strict tests**

Preferred test names if new files are clearer:

- `AiHubZipformerQnnHtpStrictDeviceTest`
- `AiHubVpcdQnnHtpStrictDeviceTest`

Expectations:

- ASR precompiled lane:
  - compiled encoder on QNN HTP
  - decoder/joiner CPU
- punctuation precompiled lane:
  - compiled `model.mobile.onnx` on QNN HTP
  - tokenizer graphs CPU

- [ ] **Step 4: Decide whether AUTO fallback is meaningful for precompiled lanes**

If CPU fallback is not a reliable interpretation for precompiled ONNX, document that and keep precompiled validation strict-only in the first pass.

- [ ] **Step 5: Run the Android test build locally**

Run:

```powershell
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Expected: the expanded instrumentation surface compiles before the device session.

## Task 6: Use The Direct QAIRT Probe As A Hard Gate

**Files:**

- Modify if needed: `bkmeeting/tools/qnn/qnn_htp_probe.cpp`
- Modify: `bkmeeting/docs/qnn/validation-log.md`
- Reference: `bkmeeting/docs/qnn/htp-device-create-failure.md`

- [ ] **Step 1: Capture the exact probe run on the chosen target**

Minimum outputs:

```text
backendBuildId
QnnDevice_getPlatformInfo
socModel
arch
signedPdSupport
deviceCreate(null)
deviceCreate(platformInfo)
deviceCreate(soc)
deviceCreate(arch)
deviceCreate(signedPd=true/false)
```

- [ ] **Step 2: Add one alternate target path if the first image still fails**

Record the second-choice plan before the rerun starts:

```text
alternate QDC image
alternate hosted device
local retail/dev board fallback
```

- [ ] **Step 3: Define the stop condition**

If the probe still fails with `14001` on the current target, stop app-level strict HTP debugging there and pivot target.

- [ ] **Step 4: Save the probe evidence immediately**

Store logs under a dated directory such as:

```text
build/qnn-device-validation/<DATE>/<TARGET>/
```

## Task 7: Run The Device Validation Ladder

**Files:**

- Modify: `bkmeeting/docs/qnn/validation-log.md`

- [ ] **Step 1: Open the tunnel and confirm device visibility**

Run:

```powershell
.\tools\qnn\open-qdc-adb-tunnel.ps1 -PrivateKeyFile <KEY> -RemoteHost <QDC_HOST> -LocalAdbPort 15037
adb -H 127.0.0.1 -P 15037 devices -l
adb -H 127.0.0.1 -P 15037 shell getprop ro.product.model
```

Expected: one target device is visible before install.

- [ ] **Step 2: Install APKs through the tunnel**

Run:

```powershell
adb -H 127.0.0.1 -P 15037 install -r app\build\outputs\apk\debug\app-debug.apk
adb -H 127.0.0.1 -P 15037 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
```

- [ ] **Step 3: Run the direct QAIRT probe first**

Expected:

- if the probe fails with `14001`, stop and pivot target
- if the probe succeeds, continue immediately to retained strict tests

- [ ] **Step 4: Run retained strict tests**

Run:

```powershell
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r -e qnn.htp.required true -e class com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r -e qnn.htp.required true -e class com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

- [ ] **Step 5: Only after retained strict, run precompiled strict**

Run the new AI Hub strict tests.

Expected:

- pass means the final Qualcomm-official lane is proven in-app
- failure after a healthy probe is now actionable at the model/provider layer

- [ ] **Step 6: Rerun AUTO fallback only when useful**

Use AUTO fallback to confirm graceful behavior, not to prove NPU execution.

## Task 8: Debug Failures By Decision Tree

**Files:**

- Modify: `bkmeeting/docs/qnn/validation-log.md`
- Reference: `bkmeeting/docs/qnn/htp-device-create-failure.md`
- Modify if needed: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/QnnProviderOptions.java`
- Modify if needed: `bkmeeting/app/src/main/java/com/navis/bkacs/runtime/DefaultOrtSessionOptionsConfigurer.java`

- [ ] **Step 1: If probe fails, classify it as environment-first**

Do not jump to graph changes.

- [ ] **Step 2: If probe succeeds but retained strict fails, classify it as ORT/provider or retained-graph work**

Look for:

```text
provider-option mismatch
unsupported op
unsupported dtype
dynamic shape rejection
RPC / backend load issue
```

- [ ] **Step 3: If retained strict passes but precompiled strict fails, classify it as precompiled-lane integration or graph-specific work**

Look specifically at:

- `model.bin` adjacency
- `io_contract.json` typed input narrowing
- compiled model session ownership

- [ ] **Step 4: Preserve the fallback discipline**

Strict must fail loudly.
AUTO may recover.
Never treat AUTO success as NPU proof.

## Task 9: Benchmark And Decide Promotion Policy

**Files:**

- Modify: `bkmeeting/docs/qnn/validation-log.md`
- Modify if needed: `bkmeeting/README.md`
- Modify if needed: `bkmeeting/modelassets/README.md`

- [ ] **Step 1: Benchmark only after a real strict success**

Minimum comparisons:

- CPU baseline
- retained QDQ strict-success path
- AI Hub precompiled strict-success path if available

- [ ] **Step 2: Record creation time and warm inference time separately**

For both ASR and punctuation.

- [ ] **Step 3: Write one production decision per family**

Choose exactly one:

```text
keep CPU default
expose AUTO as opt-in
promote AUTO on supported devices
```

- [ ] **Step 4: Run the final verification sweep that matches the decision**

Local:

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Device:

- rerun the relevant strict or AUTO instrumentation that supports the production claim

## Acceptance Criteria

- Local preflight, build, and artifact freeze are scripted and repeatable.
- QDC tunnel setup is scripted enough to avoid manual command drift.
- Device validation logs are captured into one deterministic directory per session.
- The direct QAIRT probe is always run before interpreting ORT strict failures.
- The plan distinguishes retained QDQ strict results from AI Hub precompiled strict results.
- If the current QDC image is still blocked by `14001`, the repo records a target-pivot decision instead of more blind runtime changes.
- If a strict lane passes, the repo captures diagnostics proving QNN HTP and not silent CPU fallback.
- Benchmark and promotion decisions are only made after real strict-device proof.

## Recommended Execution Order

1. Freeze exact runtime, bundle, and toolchain inputs.
2. Add local preflight and QDC helper scripts.
3. Warm local builds and verify install-ready artifacts before session time.
4. Extend the instrumentation surface so retained and precompiled lanes are both runnable.
5. Open the tunnel and run the direct QAIRT probe first.
6. Run retained strict tests.
7. Run AI Hub precompiled strict tests.
8. Debug by the probe-first decision tree.
9. Benchmark only after a real strict success.
