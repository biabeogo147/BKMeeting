# BKMeeting

`BKMeeting` is the Android app workspace for the current on-device ASR and punctuation pipeline.

This README is the repo entrypoint for build, run, and validation basics.
For working rules and repo boundaries, continue with `AGENTS.md`.
For the full documentation map, continue with `docs/README.md`.

The repo now has one clean runtime story:

- `cpuCompat`
  - emulator-safe and CPU-safe local lane
- `qnnOfficialArm64`
  - official Android QNN lane for physical Snapdragon devices

The old custom ORT / manual QAIRT app lane is no longer part of the live repo path.

## What the app does today

- streams ASR with bundle-backed Zipformer models
- runs punctuation / casing / denormalization post-process bundles
- loads models through a manifest-driven bundle contract shared with `python-model-test`
- supports CPU-safe local development plus official Android QNN validation on Snapdragon

## Packaged model namespaces

Current live bundles:

- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`
- `models/asr/zipformer/precompiled_qnn_onnx`
- `models/punctuation/vpcd/vpcd_balanced`
- `models/punctuation/vpcd/qnn_fixed_1024x128`
- `models/punctuation/vpcd/precompiled_qnn_onnx`

Recommended defaults:

- emulator / CPU: `zipformer/fp32` + `vpcd_balanced`
- Snapdragon / NPU: `precompiled_qnn_onnx` lanes validated through `qnnOfficialArm64`

## Build the app

Run commands from the `BKMeeting/` repo root.

### Emulator-safe APK

```bash
./gradlew :app:assembleCpuCompatDebug --no-daemon
```

APK:

- `app/build/outputs/apk/cpuCompat/debug/app-cpuCompat-debug.apk`

### Snapdragon / NPU APK

```bash
./gradlew :app:assembleQnnOfficialArm64Debug --no-daemon
```

APK:

- `app/build/outputs/apk/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug.apk`

Both debug APKs are self-contained for local install-and-run workflows.

## Verify locally

### Unit tests

```bash
./gradlew :app:testCpuCompatDebugUnitTest :app:testQnnOfficialArm64DebugUnitTest --no-daemon
```

### Emulator smoke

```bash
./gradlew :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
adb install -r app/build/outputs/apk/cpuCompat/debug/app-cpuCompat-debug.apk
adb install -r app/build/outputs/apk/androidTest/cpuCompat/debug/app-cpuCompat-debug-androidTest.apk
adb shell am instrument -w -r \
  -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

What this proves:

- app boots on emulator
- default lane stays CPU-safe
- `TEST SAMPLE` emits partial text before final and completes end-to-end

### Snapdragon preflight

```bash
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts
```

## Current proof state

The live official lane has already been proven on Snapdragon 8 Gen 2 through:

- strict precompiled ASR on HTP
- strict precompiled punctuation on HTP
- real app smoke on the same device

The shared UI contract has also been re-proven on emulator:

- `tv_realtime` becomes non-empty while sample inference is still running
- `tv_final` is filled only after completion

## Repo map

```text
BKMeeting/
  app/                  Android application module
  modelassets/          install-time model bundles
  docs/                 architecture, runbooks, and plans
  tools/docs/           docs governance and integrity checks
  tools/qnn/            helper scripts for official Android QNN validation
  gradle/               Gradle wrapper support
```

## Read next

- `AGENTS.md`
- `docs/README.md`
- `docs/architecture/overview.md`
- `docs/architecture/testing.md`
- `docs/qnn/playbook.md`
- `docs/qnn/android-qnn-official-migration.md`
