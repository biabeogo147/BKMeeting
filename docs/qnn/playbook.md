# QNN Playbook

This is the maintained current-state runbook for validating the official Android QNN lane in `BKMeeting`.

## Scope

Live Android model lanes:

- CPU baselines
  - `models/asr/zipformer/fp32`
  - `models/punctuation/vpcd/fp32`
  - `models/punctuation/vpcd/vpcd_balanced`
- precompiled ASR lane
  - `models/asr/zipformer/precompiled_qnn_onnx`
- retained punctuation validation lane
  - `models/punctuation/vpcd/precompiled_qnn_onnx`

The old retained candidate bundles are no longer part of the shipped Android package.

## Release delivery truth

`qnnOfficialArm64` release is not a single local `.apk` lane.

Supported current-state release shape:

- build `:app:bundleQnnOfficialArm64Release`
- treat the result as a split package derived from the AAB
- keep full offline availability through the install-time `modelassets` asset pack

Intentionally unsupported:

- promising a final artifact under `app/build/outputs/apk/qnnOfficialArm64/release/*.apk`
- claiming one-file tap-to-install delivery without changing packaging architecture or shipped payload size

The build blocks `:app:assembleQnnOfficialArm64Release` on purpose so the repo does not advertise a misleading single-APK release path.

## Validation order

Use this order:

1. local build + unit baseline
2. emulator CPU smoke
3. strict precompiled ASR on Snapdragon
4. strict precompiled VPCD on Snapdragon
5. official app-lane smoke on Snapdragon
6. realtime benchmark comparison

## Quick start

### 1. Check local prerequisites

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1
```

### 2. Build the official QNN lane

```powershell
.\gradlew.bat :app:assembleQnnOfficialArm64Debug :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

### 2b. Build the official QNN release bundle

```powershell
.\gradlew.bat :app:bundleQnnOfficialArm64Release --no-daemon
```

### 3. Open the Snapdragon tunnel

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\qnn\open-qdc-adb-tunnel.ps1 `
  -PrivateKeyFile <PRIVATE_KEY_FILE> `
  -RemoteHost <QDC_SESSION_REMOTE_HOST> `
  -LocalAdbPort 15037
```

### 4. Install the APKs

```bash
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug.apk
adb -H 127.0.0.1 -P 15037 install -r app/build/outputs/apk/androidTest/qnnOfficialArm64/debug/app-qnnOfficialArm64-debug-androidTest.apk
```

### 5. Run strict precompiled proof

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.asr.runtime.AiHubZipformerQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner

adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.postprocess.runtime.AiHubVpcdQnnHtpStrictDeviceTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

### 6. Run app smoke

```bash
adb -H 127.0.0.1 -P 15037 shell am instrument -w -r \
  -e qnn.htp.required true \
  -e class com.navis.bkacs.runtime.QnnOfficialPrecompiledLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Expected app state:

- default ASR selector -> `Zipformer (NPU)`
- default punctuation selector -> `VPCD (Quantized)`
- live punctuation selector also includes -> `VPCD (FP32)`
- runtime lane summary mentions `AI Hub precompiled ASR lane + CPU punctuation`
- sample flow shows `Realtime partial`, then `Raw output`, then `Punctuation output`
- live `Start` / `Stop` controls are hidden on the shipped config

## Local baseline before device time

Keep this baseline green before opening a cloud device:

```powershell
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
.\gradlew.bat :app:testCpuCompatDebugUnitTest --no-daemon
.\gradlew.bat :app:testQnnOfficialArm64DebugUnitTest --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebug --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64Debug --no-daemon
.\gradlew.bat :app:assembleQnnOfficialArm64DebugAndroidTest --no-daemon
```

## Emulator sanity gate

```bash
adb install -r app/build/outputs/apk/cpuCompat/debug/app-cpuCompat-debug.apk
adb install -r app/build/outputs/apk/androidTest/cpuCompat/debug/app-cpuCompat-debug-androidTest.apk
adb shell am instrument -w -r \
  -e class com.navis.bkacs.runtime.CpuCompatLaneSmokeTest \
  com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

This proves:

- the CPU baseline still works
- the new UI contract is intact
- the sample harness is realtime-paced, not fast-feed

## Realtime benchmark rerun

Use the official app lane only after strict proof is green.

Compare CPU vs NPU with:

- provider diagnostics
- `sampleDurationMs`
- `rawFinalLagAfterAudioMs`
- `punctuatedFinalLagAfterAudioMs`

If NPU looks slower than CPU, classify the result in this order:

1. wrong lane or provider fallback
2. non-ASR bottleneck
3. punctuation bottleneck
4. genuine NPU underperformance

## Artifact sync inputs

From `python-model-test`, the maintained Android sync set is now:

- `fp32`
- `precompiled_qnn_onnx` for Zipformer
- `fp32` for VPCD
- `vpcd_balanced`
- `precompiled_qnn_onnx` for VPCD retained strict validation

## QDC Appium model benchmark

The model-level CPU/NPU protocol uses a slim APK and one Appium ZIP per model. Build and package commands are documented in [QDC Appium model benchmark](qdc-appium-model-benchmark.md). Run Zipformer first; only submit the VPCD package after Zipformer produces nine complete raw results with strict HTP placement.

Do not compare CPU from one handset with NPU from another. If QDC rejects the VPCD ZIP size, retain the active blocker and use an Interactive Session only for diagnosis; do not publish that fallback as an Automated Job comparison.

## Read next

- `docs/architecture/overview.md`
- `docs/architecture/testing.md`
- `docs/qnn/validation-log.md`
- `modelassets/README.md`
