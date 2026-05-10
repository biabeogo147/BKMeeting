# Android QNN Runtime Build Handoff

This note captures the runtime prerequisites for the BKMeeting NPU deploy phase. It does not prove device execution; it defines what must be present before Android can create QNN HTP sessions.

## BKMeeting Status As Of 2026-05-10

Already in the repo:

- runtime modes: `CPU_ONLY`, `AUTO_QNN_HTP_THEN_CPU`, `QNN_HTP_STRICT`, `QNN_CPU_TEST`
- provider assignment for Zipformer and VPCD punctuation
- session option factory with strict CPU fallback disablement for QNN validation
- AUTO mode CPU fallback if QNN session creation fails
- runtime diagnostics for requested mode, selected mode, component providers, and fallback reason
- staged VPCD fixed-shape candidate at `models/punctuation/vpcd/qnn_fixed_1024x128`

Still missing before real NPU execution:

- custom QNN-enabled ONNX Runtime Android AAR
- required Qualcomm/QNN/HTP native libraries under the Android packaging path
- physical Snapdragon strict HTP validation
- benchmark data before any production promotion

The current Maven `com.microsoft.onnxruntime:onnxruntime-android:1.19.2` path remains the CPU-capable baseline. It is expected to fail QNN registration because it does not expose the QNN Java API in this repo's current setup.

## Local Readiness Snapshot

Observed in this repo session before device validation:

- Android SDK path present in `local.properties`: `D:\dev\android_sdk`
- Android NDK path is not configured yet in this workspace snapshot
- custom ORT QNN AAR staged in `app/libs/`: no
- native QNN/HTP `.so` files staged in `app/src/main/jniLibs/arm64-v8a/`: no
- local baseline checks passed:
  - `.\gradlew.bat :app:testDebugUnitTest --no-daemon`
  - `.\gradlew.bat :app:assembleDebug --no-daemon`
  - `.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon`

Gradle readiness helpers now exist:

```powershell
.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
```

The first command prints the currently selected ORT runtime source and native library inventory. The second command fails fast until the custom AAR and native QNN libraries are both staged.

## Official Runtime Facts

- ONNX Runtime QNN Execution Provider supports Android and Windows devices with Qualcomm Snapdragon SoCs.
- QNN HTP is the backend used for NPU offload. QNN CPU is useful only as an integration sanity check.
- Android QNN builds require `--use_qnn static_lib` plus `--qnn_home`, Android SDK/NDK paths, `--android_abi arm64-v8a`, and an Android API level.
- Java `OrtSession.SessionOptions` exposes `addQnn(Map<String, String>)`.
- ORT Java considers execution providers in the order they are added, and CPU EP is the default fallback unless validation mode disables fallback.

Primary references:

- https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html
- https://onnxruntime.ai/docs/build/eps.html#qnn
- https://onnxruntime.ai/docs/api/java/ai/onnxruntime/OrtSession.SessionOptions.html

## Inputs To Decide Before Building

Record these before replacing the Maven `onnxruntime-android` dependency:

- ONNX Runtime git tag or commit
- Qualcomm AI Runtime / QNN SDK version and install path
- Android SDK path
- Android NDK path
- Android API level
- Build host OS
- Target ABI: `arm64-v8a`
- Whether QNN SDK redistributable libraries may be committed or must be supplied outside git

If the NDK is not installed yet, stop here and install/pin it before attempting the ORT Android QNN build. This repo snapshot currently has the SDK path configured but no `android_sdk\ndk\...` directory present.

## Reference Build Commands

Windows:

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

Linux:

```bash
./build.sh --build_shared_lib --android --config Release --parallel \
  --use_qnn static_lib \
  --qnn_home <QNN_SDK_PATH> \
  --android_sdk_path <ANDROID_SDK_PATH> \
  --android_ndk_path <ANDROID_NDK_PATH> \
  --android_abi arm64-v8a \
  --android_api <ANDROID_API_LEVEL> \
  --cmake_generator Ninja \
  --build_dir build/Android
```

## BKMeeting Packaging Target

- Put the custom ORT Android AAR under `app/libs/` after the artifact name is finalized. The app now auto-selects a local `onnxruntime*.aar` from that folder when exactly one file is present.
- Put required QNN/HTP native libraries under `app/src/main/jniLibs/arm64-v8a/` if they are allowed to ship with the APK.
- Keep `CPU_ONLY` working with the existing runtime before enabling `AUTO_QNN_HTP_THEN_CPU`.
- Keep `QNN_HTP_STRICT` as a validation-only mode until physical Snapdragon tests pass.
- Preserve the current runtime scaffolding and swap only the ORT/QNN packaging layer unless the chosen custom ORT Java API requires a narrow adapter change.

## First Provider Options To Wire

Use `backend_type = htp` for strict NPU validation.

Use `backend_type = cpu` only for QNN provider wiring smoke tests.

For strict validation, add the session config entry:

```text
session.disable_cpu_ep_fallback = 1
```

QNN provider should be added before relying on CPU fallback. VPCD tokenizer sessions should not receive QNN provider options in the first slice.

## Model Targets

- ASR: `models/asr/zipformer/qnn_u16u8`, start with encoder on QNN HTP and decoder/joiner on CPU.
- VPCD: `models/punctuation/vpcd/qnn_fixed_1024x128/model.mobile.onnx`, with tokenizer graphs on CPU.
- VPCD tokenizers: CPU only.

## Validation Gate

Do not promote QNN mode until all are recorded in `docs/qnn-device-validation.md`:

- exact ORT build input versions
- native library inventory
- APK build result
- emulator or non-NPU CPU fallback result
- physical Snapdragon strict HTP result for Zipformer encoder
- physical Snapdragon strict HTP result for VPCD fixed-shape model session
- benchmark decision: CPU default, opt-in AUTO, or promoted AUTO
