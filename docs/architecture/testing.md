# Testing Guide

This document groups the current verification entry points for `BKMeeting`.

Unless noted otherwise, run commands from the `BKMeeting/` repo root.

## Verification layers

### 1. Unit tests

Use unit tests for:

- bundle manifest parsing and asset resolution
- runtime config parsing and defaults
- provider assignment and session-option policy
- punctuation and ASR helper behavior

Baseline command:

```bash
./gradlew :app:testCpuCompatDebugUnitTest :app:testQnnOfficialArm64DebugUnitTest --no-daemon
```

On Windows, use `gradlew.bat`.

### 2. Instrumentation tests

Use instrumentation tests for:

- punctuation tokenizer parity
- punctuation golden-output parity
- Zipformer bundle parity
- runtime fallback behavior

Build prerequisites:

```bash
./gradlew :app:assembleCpuCompatDebug --no-daemon
./gradlew :app:assembleCpuCompatDebugAndroidTest --no-daemon
./gradlew :app:assembleQnnOfficialArm64Debug --no-daemon
./gradlew :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

### 3. Physical-device validation

Use a Snapdragon device for:

- strict QNN HTP validation
- final AUTO fallback confirmation on real hardware
- benchmark collection before any promotion decision

The maintained device runbook lives in `docs/qnn/playbook.md`.

## Recommended local baseline

Before touching a device, keep this baseline green:

```bash
./gradlew :app:verifyQnnRuntimePackageInputs --no-daemon
./gradlew :app:testCpuCompatDebugUnitTest :app:testQnnOfficialArm64DebugUnitTest --no-daemon
./gradlew :app:assembleCpuCompatDebug --no-daemon
./gradlew :app:assembleQnnOfficialArm64Debug --no-daemon
./gradlew :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

Interpretation:

- `verifyQnnRuntimePackageInputs`
  - hard gate; must pass before claiming the repo is ready for strict QNN device validation

## Focused instrumentation entry points

### Punctuation tokenizer parity

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizerParityTest \
  --no-daemon
```

### Punctuation golden output

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.PunctuationBundleGoldenOutputTest \
  --no-daemon
```

### Zipformer bundle parity

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest \
  --no-daemon
```

### ASR AUTO fallback

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest \
  --no-daemon
```

### VPCD AUTO fallback

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest \
  --no-daemon
```

### ASR strict QNN HTP

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest \
  -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true \
  --no-daemon
```

### VPCD strict QNN HTP

```bash
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest \
  -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true \
  --no-daemon
```

## When to prefer `adb shell am instrument`

On Qualcomm Device Cloud, direct instrumentation has been more reliable than Gradle UTP.

When the device is already connected through an ADB remote host or SSH tunnel, prefer:

```bash
adb -H 127.0.0.1 -P <ADB_PORT> shell am instrument -w -r ...
```

Use the exact commands from `docs/qnn/playbook.md`.

## Emulator-safe smoke baseline

Use the `cpuCompat` surface for emulator and CPU-safe local sanity runs.

Install:

```bash
adb install -r app/build/outputs/apk/cpuCompat/debug/app-cpuCompat-debug.apk
adb install -r app/build/outputs/apk/androidTest/cpuCompat/debug/app-cpuCompat-debug-androidTest.apk
```

Run the maintained smoke test:

```bash
adb shell am instrument -w -r \
  -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

What this covers:

- app boots on emulator on the maintained `cpuCompat` surface
- runtime detection classifies translated `arm64-v8a` on `x86_64` emulator as the CPU-safe lane
- default lane selection is `zipformer/fp32` plus `vpcd_balanced`
- `Test Sample` completes end-to-end on emulator

## Realtime benchmark harness

Use the maintained benchmark harness when comparing realtime phases or validating that a performance change actually improved the shared Android path.

Primary scripts:

```bash
powershell -ExecutionPolicy Bypass -File .\tools\perf\run-android-realtime-benchmark.ps1 -Variant cpuCompatDebug -Runs 5 -Label <phase-label>
powershell -ExecutionPolicy Bypass -File .\tools\perf\summarize-android-realtime-benchmark.ps1
```

Primary app-side contract:

- `app/src/androidTest/java/com/navis/bkacs/asr/runtime/RealtimePerfInstrumentationTest.java`
- `app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`

Use this harness for:

- median and p95 comparison between accepted phases
- `TTFP_MS`, `PARTIAL_GAP_MS`, `FINAL_MS`, and partial-count tracking
- emulator-safe validation before asking for a Snapdragon rerun

Historical benchmark-plan detail remains in `docs/plans/archive/2026-05-23-android-realtime-benchmark-protocol.md`, but this section is the maintained current-state entrypoint.

## Test policy notes

- `zipformer/qnn_u16u8` does not require exact FP32 transcript parity.
- For the quantized Zipformer candidate, the runtime gate is:
  - bundle loads
  - no `Decode error:`
  - transcript is non-empty and usable
- VPCD strict QNN validation targets `qnn_fixed_1024x128`, not the dynamic `vpcd_balanced` namespace.
- VPCD tokenizer graphs stay on CPU in the first QNN slice.

## Read next

- `docs/qnn/playbook.md`
- `docs/qnn/validation-log.md`
