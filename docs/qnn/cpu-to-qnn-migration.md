# From CPU Baseline To The Current QNN Bring-Up

This document explains the actual path used in `BKMeeting` to move from a normal Android CPU-only app to the current Qualcomm QNN bring-up state.

Use this file when you need the reasoning behind the migration order.
Use `docs/qnn/playbook.md` when you want the maintained execution runbook.
Use `docs/qnn/validation-log.md` for dated results and blockers.
Use `docs/qnn/htp-device-create-failure.md` for the current hosted-device `14001` blocker.

## Why this document exists

The QNN work in this repo was not a single "flip one switch" change.
We had to move in layers:

1. keep the Android app correct on CPU
2. keep the model bundle contract stable
3. add runtime policy and fallback controls
4. swap in a QNN-capable ONNX Runtime
5. stage Qualcomm runtime libraries
6. validate on real Snapdragon hardware
7. isolate the remaining blocker below ORT

That order matters. If we skip layers, every failure looks the same and debugging gets expensive very quickly.

## Version anchors for the current bring-up

These are the important versions for the current repo state.

### Android app baseline

- `compileSdk = 36`
- `targetSdk = 36`
- `minSdk = 33`
- Java source/target compatibility for the app: `11`
- CPU-safe default ORT dependency when no custom AAR is staged:
  - `com.microsoft.onnxruntime:onnxruntime-android:1.19.2`
- ORT Extensions dependency:
  - `com.microsoft.onnxruntime:onnxruntime-extensions-android:0.13.0`

### Custom QNN runtime package used in the current bring-up

- ONNX Runtime source snapshot:
  - `third_party/onnxruntime-v1.17.1`
- ONNX Runtime commit recorded in the current plan:
  - `8f5c79cb63f09ef1302e85081093a3fe4da1bc7d`
- QAIRT / QNN SDK:
  - `2.46.0.260424`
- Target ABI:
  - `arm64-v8a`
- Android API used for the custom ORT build:
  - `33`
- Preferred NDK for long-term maintenance:
  - `r26c`
- Maintained helper-script baseline:
  - Windows-host `r26c`

### Why the versions look mixed

This repo deliberately keeps two ORT tracks visible:

- CPU baseline path:
  - Maven ORT `1.19.2`
- custom QNN path:
  - vendored ORT `v1.17.1`

Why:

- Maven `1.19.2` is a clean CPU fallback for day-to-day Android development
- the QNN bring-up needed a custom AAR with Java QNN hooks
- the vendored `v1.17.1` snapshot was the repo's controlled source base for that custom AAR
- QAIRT `2.46.0.260424` also aligns more naturally with the older ORT/QNN integration path than the plain Maven CPU package

Do not silently "upgrade everything to the newest version" during bring-up. Version alignment is part of the problem being solved.

Historical note:

- an earlier exploratory bring-up also worked far enough to produce a package with Windows-host `r30-beta1`
- that is no longer the maintained default
- the standardized baseline for scripts and docs is now Windows-host `r26c`

## Step 1: Freeze a working CPU baseline first

### What we kept true

- the app must still run without any Qualcomm-specific runtime package
- the default Android dependency path must stay CPU-safe
- unit tests and APK assembly must pass before QNN work starts

### Why we did this first

If CPU baseline is unstable, every later device failure becomes ambiguous:

- app bug
- bundle bug
- ORT packaging bug
- QNN bug
- device bug

Starting from a stable CPU baseline gives us a control group.

### Practical effect in this repo

- `app/build.gradle.kts` still falls back to Maven ORT `1.19.2` when no custom AAR is staged
- the CPU path remains the safe development mode

## Step 2: Keep the model-bundle contract stable before touching runtime packaging

### What changed

We did not invent a separate Android asset flow just for QNN.
Instead, we kept the manifest-driven bundle contract and staged both:

- CPU baselines
- QNN candidate bundles

Current targets:

- ASR CPU baseline:
  - `models/asr/zipformer/fp32`
- ASR QNN candidate:
  - `models/asr/zipformer/qnn_u16u8`
- punctuation CPU baseline:
  - `models/punctuation/vpcd/vpcd_balanced`
- punctuation QNN candidate:
  - `models/punctuation/vpcd/qnn_fixed_1024x128`

### Why this mattered

If Android loader logic changes at the same time as QNN runtime changes, we cannot tell whether failures come from:

- asset layout
- manifest metadata
- wrong filenames
- QNN runtime setup

By keeping the bundle contract stable, QNN work stays focused on runtime and device behavior.

## Step 3: Add explicit runtime modes before adding the real QNN package

### What changed

The Android runtime was expanded to support:

- `CPU_ONLY`
- `AUTO_QNN_HTP_THEN_CPU`
- `QNN_HTP_STRICT`
- `QNN_CPU_TEST`

Provider-aware assignment was added for both ASR and punctuation.

### Why this mattered

We needed two different truths:

- a practical mode that can fall back and keep the app runnable
- a strict mode that refuses silent CPU fallback and acts as proof gate

Without a strict mode, the app can appear to "work on NPU" while actually running on CPU.
That false positive happened once already during bring-up, and the explicit mode split is what let us catch and fix it.

## Step 4: Build a custom ORT Android AAR instead of relying on Maven ORT

### What changed

We built a custom ORT Android package from vendored ORT source and patched the Java layer so Android code can register the QNN provider explicitly.

Current helper flow:

- `tools/qnn/build-ort-android-qnn.ps1`
- `tools/qnn/package-ort-android-qnn-aar.ps1`

### Why this mattered

The plain Maven dependency was enough for CPU but not for the QNN execution-provider work in this repo.

The key blocker was Java API surface:

- we needed `OrtProvider.QNN`
- we needed `OrtSession.SessionOptions.addQnn(Map<String, String>)`

Without that, the app could not express QNN provider registration cleanly from Java.

### Important version note

The current custom AAR was built from:

- ORT source: `v1.17.1`
- QAIRT: `2.46.0.260424`

That pairing is part of the current bring-up story and should be treated as intentional until a newer validated pair replaces it.

## Step 5: Stage QAIRT runtime libraries into the app

### What changed

We staged Qualcomm runtime libraries under:

- `app/src/main/jniLibs/arm64-v8a/`

Current helper:

- `tools/qnn/stage-qairt-runtime.ps1`

The staged set includes:

- `libQnnSystem.so`
- `libQnnHtp.so`
- `libQnnHtpPrepare.so`
- versioned `libQnnHtpV*.so`

### Why this mattered

The custom ORT AAR alone is not enough.
ORT can expose the QNN provider in Java and JNI, but the provider still needs Qualcomm runtime libraries on the device.

This is the dividing line:

- ORT AAR gives the app a QNN-capable ORT runtime shell
- QAIRT `.so` files provide the Qualcomm backend implementation

### What was manual here

The `.so` files themselves were copied from QAIRT, not self-built.
The manual part was:

- choosing which QAIRT Android libraries to stage
- placing them into the APK packaging path
- verifying inventory and hashes

That is why package-content mismatch remains one of the active hypotheses in the current blocker analysis.

## Step 6: Add local package verification before spending device time

### What changed

Gradle now checks the staged runtime package with:

- `:app:printQnnRuntimePackageStatus`
- `:app:verifyQnnRuntimePackageInputs`

These checks verify:

- exactly one custom ORT AAR is staged
- `classes.jar` exists
- `OrtSession.SessionOptions` exists
- `addQnn(Map)` is visible
- native QNN libraries are present

### Why this mattered

Cloud device time is expensive.
We needed a fast local gate that catches obvious packaging problems before opening a tunnel or installing multi-gigabyte APKs.

## Step 7: Add the missing provider options that QNN really needs

### What changed

The current bring-up added explicit backend paths:

- `QNN_HTP` -> `backend_path = libQnnHtp.so`
- `QNN_CPU` -> `backend_path = libQnnCpu.so`

### Why this mattered

Before this fix, the device-side runtime crashed at:

- `QNNExecutionProvider: No backend path provided.`

This was an important lesson: "QNN libraries are present" is not the same as "QNN provider options are complete."

## Step 8: Validate on a real Snapdragon device, not just emulator or local CPU

### What changed

We validated through Qualcomm Device Cloud using:

- SSH tunnel to remote ADB
- direct `adb shell am instrument`

Why direct instrumentation:

- it proved more reliable in this environment than Gradle UTP

### Why this mattered

Emulator and local builds can prove:

- packaging
- unit behavior
- fallback behavior

They cannot prove:

- real HTP device creation
- real Qualcomm backend setup
- real hosted-device behavior

That proof only exists on a real Snapdragon target.

## Step 9: Fix truthfulness bugs in AUTO mode before trusting results

### What changed

During device validation we found that AUTO mode could look successful even when QNN setup had already failed and ORT silently ended up on CPU.

BKMeeting now probes strict QNN first inside AUTO mode.
If strict probe fails:

- AUTO falls back to CPU
- diagnostics report that fallback truthfully

### Why this mattered

This was one of the most important correctness fixes in the entire bring-up.
Without it, benchmark or validation data could be mislabeled as "QNN success" even though the device never reached working HTP execution.

## Step 10: Fix real app bugs discovered along the way

### What changed

We also found and fixed a real VPCD fallback bug in the fixed-shape punctuation path.

### Why this mattered

Bring-up work always flushes out unrelated edge cases.
Fixing them early keeps the later device results cleaner and reduces noise in root-cause analysis.

## Step 11: Isolate the current blocker below ORT

### What changed

We wrote a direct QAIRT probe:

- `tools/qnn/qnn_htp_probe.cpp`

This probe removes BKMeeting runtime wiring and ORT session management from the equation and asks a narrower question:

- can the hosted device create an HTP QNN device at all?

### Why this mattered

The direct probe showed:

- `QnnDevice_getPlatformInfo(...)` succeeds
- `QnnDevice_create(...)` fails with `14001`

That means the current blocker reproduces below ORT.

### Current interpretation

The current hosted-device blocker is:

```text
QNN_DEVICE_ERROR_INVALID_CONFIG (14001)
```

Most likely cause classes now are:

1. hosted-device image or policy mismatch
2. QAIRT userspace and device-image compatibility mismatch
3. incomplete or incorrect staged runtime package
4. only after those, ORT/provider-specific tuning

This is why the current next step is not "keep changing model graph blindly."

## What is already proven at the current stage

- the app builds with the staged custom ORT runtime
- the app installs on a real Snapdragon target
- strict-device instrumentation runs on the hosted device
- ORT reaches QNN backend loading on device
- missing `addQnn(Map)` is no longer the blocker
- missing `backend_path` is no longer the blocker
- AUTO mode now reports CPU fallback honestly
- direct QAIRT probing reproduces the hosted-device failure below ORT

## What is not proven yet

- successful `QnnDevice_create(...)` on the hosted image
- strict ASR QNN HTP ownership with CPU fallback disabled
- strict punctuation-model QNN HTP ownership with CPU fallback disabled
- benchmark evidence for a production promotion decision

## The practical lesson from this migration

The correct sequence was:

1. stabilize CPU baseline
2. preserve a single bundle contract
3. add explicit runtime modes
4. build the custom ORT Java surface
5. stage QAIRT runtime libraries
6. verify packaging locally
7. validate on real Snapdragon hardware
8. add truthful fallback reporting
9. isolate the blocker below ORT

Why this sequence worked:

- every phase narrowed the failure surface
- each later step had a clear control group from the earlier phase
- when the hosted-device blocker appeared, we had enough instrumentation to prove where it was not

## Recommended next move from the current state

The next best step is not more app refactoring.
It is one of these:

1. compare staged `.so` inventory against a verbatim QPM3-extracted QAIRT package
2. try a second hosted image or second Snapdragon device
3. try a second QAIRT version

Only after `QnnDevice_create(...)` succeeds should we spend more time on strict graph coverage or benchmark interpretation.

## Related docs

- `docs/qnn/playbook.md`
- `docs/qnn/htp-device-create-failure.md`
- `docs/qnn/validation-log.md`
- `docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md`
