# BKMeeting

`BKMeeting` is the Android workspace for the current on-device ASR + punctuation stack.

Start here for the live app surface. Then continue with `AGENTS.md` and `docs/README.md`.

## Runtime surfaces

- `cpuCompat`
  - emulator-safe and CPU-safe local lane
- `qnnOfficialArm64`
  - official Android QNN lane for physical Snapdragon devices

The old retained QNN candidate lanes are no longer part of the shipped Android package.

## Live model surface

The app now exposes this live selector surface:

- `Zipformer (CPU)` -> `models/asr/zipformer/fp32`
- `Zipformer (NPU)` -> `models/asr/zipformer/precompiled_qnn_onnx`
- `VPCD (Quantized)` -> `models/punctuation/vpcd/vpcd_balanced`
- `VPCD (FP32)` -> `models/punctuation/vpcd/fp32`

Retained validation-only bundle:

- `models/punctuation/vpcd/precompiled_qnn_onnx`
  - kept for strict / lab validation, not for the default live selector surface

Defaults:

- CPU / emulator -> `Zipformer (CPU)` + `VPCD (Quantized)`
- packaged Snapdragon surface -> `Zipformer (NPU)` + `VPCD (Quantized)`

## UI shape

The main screen is organized into:

- `Session Controls`
  - state, runtime lane, last error
  - ASR selector, punctuation selector, sample selector
  - sample action by default; live start / stop stay behind config
- `Transcript Outputs`
  - `Realtime partial`
  - `Raw output`
  - `Punctuation output`
- `Token timestamps`

`Test Sample` is timeline-faithful now:

- sample chunks are fed on a realtime wall-clock schedule
- partial text is not allowed to look ahead past future audio
- raw final and punctuated final are held until sample playback has reached audio end

Shipped default:

- `ui.liveControlsEnabled = false` in `asr_config.json`
- the default app surface is sample-only unless a different config re-enables live controls

## Build

Run from the `BKMeeting/` repo root.

### CPU / emulator APK

```bash
./gradlew :app:assembleCpuCompatDebug --no-daemon
```

### Snapdragon / NPU APK

```bash
./gradlew :app:assembleQnnOfficialArm64Debug --no-daemon
```

### Snapdragon / NPU release delivery

```bash
./gradlew :app:bundleQnnOfficialArm64Release --no-daemon
```

`qnnOfficialArm64` release is intentionally not a single local `.apk`.
The shipped offline model surface lives in the install-time `modelassets` asset pack, so the maintained release truth is `AAB -> split/APKS delivery`.
`assembleQnnOfficialArm64Release` is blocked on purpose to avoid producing a misleading artifact path under `app/build/outputs/apk/qnnOfficialArm64/release/`.

## Verification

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
- live start / stop controls are hidden on the shipped config
- sample selector is populated from the active ASR bundle
- `tv_realtime` fills while playback is still running
- `tv_raw_output` and `tv_final` populate in order

### Snapdragon strict proof

```bash
adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

App-flow smoke on device:

```bash
adb shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.runtime.QnnOfficialPrecompiledLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

## Current perf contract

Realtime sample benchmarking now tracks:

- `sampleDurationMs`
- `rawFinalLagAfterAudioMs`
- `punctuatedFinalLagAfterAudioMs`
- existing partial / final timing counters

This keeps CPU-vs-NPU comparisons meaningful even though `Test Sample` now runs in realtime instead of fast-feed mode.

## Read next

- `AGENTS.md`
- `docs/README.md`
- `docs/architecture/overview.md`
- `docs/architecture/testing.md`
- `docs/qnn/playbook.md`
- `modelassets/README.md`
