# Testing Guide

This document lists the maintained verification entry points for `BKMeeting`.

## Verification layers

### 1. Unit tests

Use unit tests for:

- bundle manifest parsing and asset resolution
- provider assignment and runtime config behavior
- sample catalog parsing and label generation
- realtime sample scheduling
- perf snapshot math
- ViewModel state transitions

Baseline command:

```bash
./gradlew :app:testCpuCompatDebugUnitTest :app:testQnnOfficialArm64DebugUnitTest --no-daemon
```

### 2. Emulator-safe instrumentation

Use emulator / CPU-safe instrumentation for:

- main UI smoke
- realtime sample flow ordering
- realtime perf snapshot publishing

Build prerequisites:

```bash
./gradlew :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
```

### 3. Physical-device validation

Use a Snapdragon device for:

- strict precompiled ASR validation
- strict retained precompiled VPCD validation
- official app-lane smoke with precompiled ASR + CPU punctuation
- CPU-vs-NPU benchmark comparison

The maintained device runbook lives in `docs/qnn/playbook.md`.

Release packaging note:

- validate `qnnOfficialArm64` release delivery with `:app:bundleQnnOfficialArm64Release`
- do not treat `:app:assembleQnnOfficialArm64Release` as a supported acceptance path

## Recommended local baseline

Keep this baseline green before using a cloud or physical device:

```bash
./gradlew :app:verifyQnnRuntimePackageInputs --no-daemon
./gradlew :app:testCpuCompatDebugUnitTest :app:testQnnOfficialArm64DebugUnitTest --no-daemon
./gradlew :app:assembleCpuCompatDebug --no-daemon
./gradlew :app:assembleQnnOfficialArm64Debug --no-daemon
./gradlew :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

## Focused instrumentation entry points

### CPU-safe app smoke

```bash
adb shell am instrument -w -r \
  -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

This covers:

- app boots on emulator
- default lane is CPU-safe
- shipped sample-only controls stay intact
- sample selector is visible and populated
- `tv_realtime`, `tv_raw_output`, and `tv_final` populate in the expected order
- no decode error sentinel leaks into transcript fields

### Sample realtime flow

```bash
adb shell am instrument -w -r \
  -e class com.navis.bkacs.asr.runtime.SampleFlowInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

This covers:

- partial text appears before raw final
- raw final appears before punctuated final
- first partial lands while sample playback is still in progress
- raw / punctuated outputs do not expose decode-error sentinels

### Realtime perf contract

```bash
adb shell am instrument -w -r \
  -e class com.navis.bkacs.asr.runtime.RealtimePerfInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

This covers:

- `sampleDurationMs`
- `rawFinalLagAfterAudioMs`
- `punctuatedFinalLagAfterAudioMs`
- existing partial / final metrics

### ASR AUTO fallback

```bash
adb shell am instrument -w -r \
  -e class com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

### VPCD AUTO fallback

```bash
adb shell am instrument -w -r \
  -e class com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

### ASR strict precompiled QNN HTP

```bash
adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

### VPCD strict precompiled QNN HTP

```bash
adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

This remains a retained validation lane, not the shipped live punctuation default.

### Official app-lane Snapdragon smoke

```bash
adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.runtime.QnnOfficialPrecompiledLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

## Benchmark notes

The realtime benchmark harness should now compare CPU and NPU using audio-relative timing, not fast-feed timing.

Important fields:

- `sampleDurationMs`
- `rawFinalLagAfterAudioMs`
- `punctuatedFinalLagAfterAudioMs`

Interpretation rule:

- if NPU seems slower than CPU, first check provider diagnostics and fallback reason before blaming raw model throughput

### Model-level QDC Appium benchmark

`qnnOfficialArm64Benchmark` is a separate debuggable build type. It uses ONNX Runtime QNN 1.24.3 and QNN runtime 2.45, but it does not inherit debug `modelassets`. Appium pushes one model-specific payload into external files and executes FP32 CPU, AIMET QDQ CPU, and compiled QNN HTP NPU in fresh processes on the same allocated phone.

The in-app timer surrounds only `OrtSession.run()`. Tensor loading, dtype adaptation, output inspection, JSON writing, and Appium actions are outside the measured interval. Each configuration has three runs, each with 10 warm-ups and 100 measured invocations. Strict NPU sessions set `session.disable_cpu_ep_fallback=1`; a result is not valid NPU evidence merely because the request selected QNN.

This is not realtime or end-to-end app performance. Zipformer measures the encoder only. VPCD measures one model invocation and excludes tokenizer/autoregressive host work. See [QDC Appium model benchmark](../qnn/qdc-appium-model-benchmark.md).

## Read next

- `docs/qnn/playbook.md`
- `docs/qnn/validation-log.md`
