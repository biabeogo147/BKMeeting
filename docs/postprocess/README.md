# Android Post-process Runtime

This document describes the current Android punctuation runtime after the `vietnamese-punc-cap-denorm-v1` migration to the shared `modelassets` bundle contract.

## What the runtime does now

- Android no longer depends on the handwritten `DictionaryPunctuationTokenizer`.
- The runtime loads tokenizer graphs and ID bridge files exported from Python.
- `PunctuationRuntime` resolves a local cache directory under `filesDir/models/punctuation/vpcd`.
- Bundle assets are read from the install-time asset pack namespace `models/punctuation/vpcd`.
- Local debug tasks can mirror `modelassets` into the base debug APK so punctuation and ASR can run directly from IDE/emulator without bundletool.
- The release-style AAB still reads punctuation from the install-time asset pack.

## Dead code removed in this cleanup step

- Removed unused fields from the Android-side bundle parser in `PunctuationBundleManifest`.
- Removed the unused `requiredBundleFiles()` helper.
- Removed the dead `PunctuationModelPathResolver.buildAssetPath(...)` wrapper.
- Removed the test-only no-arg constructor from `PunctuationProcessor`.
- Stopped copying `golden_samples.jsonl` into the Android runtime cache because the app never reads it.
- Removed unused `bundleRootDir` and `goldenSamplesPath` path fields from resolved bundle/model path objects.

Note: production runtime still does not consume `golden_samples.jsonl`, but the new Android instrumentation parity test reads it from `app/src/androidTest/assets` to verify tokenizer encode parity against the Python-exported bundle.

## Runtime architecture

1. `PunctuationModelCatalog` selects the active punctuation bundle.
2. `PunctuationModelPathResolver` resolves a local cache directory under `filesDir`.
3. `PunctuationBundleAssetResolver` copies the manifest and runtime-required files from packaged assets.
4. `PunctuationBundleManifest` defines the filenames and tokenizer/model limits needed by Android.
5. `PunctuationOnnxSessionManager` loads `model.mobile.onnx`.
6. `OrtTokenizerSessionManager` loads `tokenizer.encode.onnx` and `tokenizer.decode.onnx` with ORT Extensions custom ops.
7. `OrtPunctuationTokenizer` maps tokenizer IDs to model IDs and back through the exported bridge JSON files.
8. `PunctuationInferenceEngine` runs greedy decoding on top of the manifest-driven tokenizer/model pair.
9. `PunctuationRuntime` is used by the ASR pipeline through `StreamingAsrOrchestrator`.

## Android golden-sample parity test

- `OrtPunctuationTokenizerParityTest` lives in `app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`.
- The test packages a tokenizer-only fixture subset from `app/src/androidTest/assets/postprocess/punctuation/vpcd`.
- On device, it copies those fixtures into `filesDir/androidTest/punctuation/vpcd`, loads the real ORT tokenizer sessions, and checks that every `raw_text` line in `golden_samples.jsonl` produces the exported `input_ids`.
- The instrumentation test intentionally does not package `model.mobile.onnx`; it verifies tokenizer parity only.

## Important Android files

- `app/src/main/java/com/navis/bkacs/postprocess/api/PostProcessConfig.java`
- `app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- `app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleManifest.java`
- `app/src/main/java/com/navis/bkacs/postprocess/bundle/PunctuationBundleAssetResolver.java`
- `app/src/main/java/com/navis/bkacs/postprocess/storage/PunctuationModelPathResolver.java`
- `app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtTokenizerSessionManager.java`
- `app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizer.java`
- `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java`
- `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`
- `modelassets/src/main/assets/models/punctuation/vpcd`
- `app/src/androidTest/java/com/navis/bkacs/postprocess/tokenizer/OrtPunctuationTokenizerParityTest.java`
- `app/src/androidTest/assets/postprocess/punctuation/vpcd`

## End-to-end usage

### 1. Export the Android bundle from Python

Run from `python-model-test`:

```powershell
& 'D:\Anaconda\envs\speech2text\python.exe' .\export_android_punctuation_bundle.py `
  --model-dir .\assets\vietnamese-punc-cap-denorm-v1 `
  --output-dir .\build\android_bundle\vpcd `
  --model-variant vpcd_balanced `
  --asset-namespace models/punctuation/vpcd

& 'D:\Anaconda\envs\speech2text\python.exe' .\verify_android_punctuation_bundle.py `
  --model-dir .\assets\vietnamese-punc-cap-denorm-v1 `
  --bundle-dir .\build\android_bundle\vpcd
```

### 2. Sync the bundle into Android

Run from `bkmeeting`:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\postprocess\sync_android_punctuation_bundle.ps1 `
  -BundleDir ..\python-model-test\build\android_bundle\vpcd `
  -AssetPackDir .\modelassets\src\main\assets\models\punctuation\vpcd `
  -AndroidTestFixturesDir .\app\src\androidTest\assets\postprocess\punctuation\vpcd
```

### 3. Run Android unit tests

```powershell
$env:JAVA_HOME='D:\dev\jdk-21'
$env:GRADLE_USER_HOME='D:\DS-AI\BKMeeting-Research\_gradle_home'
$env:ANDROID_USER_HOME='D:\DS-AI\BKMeeting-Research\_android_user'
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

### 4. Build Android instrumentation test artifacts

```powershell
$env:JAVA_HOME='D:\dev\jdk-21'
$env:GRADLE_USER_HOME='D:\DS-AI\BKMeeting-Research\_gradle_home'
$env:ANDROID_USER_HOME='D:\DS-AI\BKMeeting-Research\_android_user'
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

### 5. Run the golden-sample parity test on a device/emulator

```powershell
$env:JAVA_HOME='D:\dev\jdk-21'
$env:GRADLE_USER_HOME='D:\DS-AI\BKMeeting-Research\_gradle_home'
$env:ANDROID_USER_HOME='D:\DS-AI\BKMeeting-Research\_android_user'
.\gradlew.bat :app:connectedDebugAndroidTest `
  -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.tokenizer.OrtPunctuationTokenizerParityTest `
  --no-daemon
```

This test path needs a working `adb` connection and a booted device/emulator.

### 6. Build the install-time AAB

```powershell
$env:JAVA_HOME='D:\dev\jdk-21'
$env:GRADLE_USER_HOME='D:\DS-AI\BKMeeting-Research\_gradle_home'
$env:ANDROID_USER_HOME='D:\DS-AI\BKMeeting-Research\_android_user'
.\gradlew.bat :app:bundleDebug --no-daemon
```

### 7. Install locally with bundletool

```powershell
java -jar <path-to-bundletool.jar> build-apks `
  --bundle=app/build/outputs/bundle/debug/app-debug.aab `
  --output=app/build/outputs/bundle/debug/app-debug.apks `
  --local-testing

java -jar <path-to-bundletool.jar> install-apks `
  --apks=app/build/outputs/bundle/debug/app-debug.apks
```

Use `bundletool` for local device testing because install-time asset packs are delivered from the app bundle, not from a plain standalone APK.

For local debug development, `assembleDebug`, `installDebug`, `assembleDebugAndroidTest`, and `connectedDebugAndroidTest` mirror `modelassets/src/main/assets` into the base debug APK automatically. That keeps the runtime path `models/...` identical between local debug runs and the asset-pack-backed AAB.

## What I verified for this step

- `:app:testDebugUnitTest`: PASS after the dead-code cleanup.
- `:app:compileDebugAndroidTestJavaWithJavac`: PASS with `OrtPunctuationTokenizerParityTest`.
- `:app:assembleDebugAndroidTest`: PASS and the test APK now contains the tokenizer fixtures under `assets/postprocess/punctuation/vpcd/...`.
- `:app:assembleDebug`: PASS and the debug APK contains `assets/models/punctuation/vpcd/...` plus `assets/models/asr/...` for local development.
- `:app:bundleDebug`: PASS and the AAB keeps those same model files inside `modelassets/...` without base-module duplication.
- The punctuation runtime still compiles and the tokenizer/inference tests still pass.
- Temporary helper files used during patching were removed from the workspace root.

## Current caveat

This sandbox still cannot use `adb` because it cannot create `C:\Users\CodexSandboxOnline\.android`, so the repo verifies unit tests plus instrumentation build artifacts locally, but not device execution. On your machine, `connectedDebugAndroidTest` and IDE debug runs should use the mirrored debug APK path, while `bundletool` remains the right choice when you want to validate real install-time asset-pack delivery.
