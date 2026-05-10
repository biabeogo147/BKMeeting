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
./gradlew :app:testDebugUnitTest --no-daemon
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
./gradlew :app:assembleDebug --no-daemon
./gradlew :app:assembleDebugAndroidTest --no-daemon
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
./gradlew :app:printQnnRuntimePackageStatus --no-daemon
./gradlew :app:verifyQnnRuntimePackageInputs --no-daemon
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:assembleDebug --no-daemon
./gradlew :app:assembleDebugAndroidTest --no-daemon
```

Interpretation:

- `printQnnRuntimePackageStatus`
  - inventory only; prints which ORT runtime source and native QNN libs are visible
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
