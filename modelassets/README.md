# modelassets

`modelassets` is the install-time Play Asset Delivery pack for model bundles that must ship inside the Android App Bundle.

## Final state

- Pack name: `modelassets`
- Delivery mode: `install-time`
- Current namespaces:
  - `models/asr/zipformer/fp32`
  - `models/asr/zipformer/int8`
  - `models/asr/vietasr-finetune/fp32`
  - `models/asr/vietasr-finetune/int8`
  - `models/punctuation/vpcd`
- The Android runtime now reads acoustic and punctuation models from this shared namespace.
- The base app no longer packages `app/src/main/assets` directly; it now packages only `app/src/main/baseassets`.

## What was implemented

- Added the `:modelassets` module with `com.android.asset-pack`.
- Wired `:app` to the asset pack through `assetPacks += listOf(":modelassets")`.
- Moved the checked-in acoustic model files into `modelassets/src/main/assets/models/asr/...`.
- Kept only `encoder`, `decoder`, `joiner`, and `tokens.txt` for ASR. Legacy `bpe.model` files were not migrated because runtime no longer uses them.
- Synced the exported Python bundle into `modelassets/src/main/assets/models/punctuation/vpcd`.
- Added a paired tokenizer-only fixture sync into `app/src/androidTest/assets/postprocess/punctuation/vpcd` for Android parity tests.
- Added a debug-build mirror path: `assembleDebug`, `installDebug`, and `connectedDebugAndroidTest` can package `modelassets` into the base debug APK for local development, while `bundleDebug` keeps assets only in the asset pack.
- Verified that the generated AAB contains the ASR models and punctuation bundle inside the asset pack.

## Current bundle contents

`models/asr/...` contains:

- `encoder*.onnx`
- `decoder*.onnx`
- `joiner*.onnx`
- `tokens.txt`

`models/punctuation/vpcd` contains:

- `bundle_manifest.json`
- `model.mobile.onnx`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`
- `golden_samples.jsonl`

## How to use

1. Sync a fresh bundle from `python-model-test`:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\postprocess\sync_android_punctuation_bundle.ps1 `
  -BundleDir ..\python-model-test\build\android_bundle\vpcd `
  -AssetPackDir .\modelassets\src\main\assets\models\punctuation\vpcd `
  -AndroidTestFixturesDir .\app\src\androidTest\assets\postprocess\punctuation\vpcd
```

2. Build the app bundle:

```powershell
$env:JAVA_HOME='D:\dev\jdk-21'
$env:GRADLE_USER_HOME='D:\DS-AI\BKMeeting-Research\_gradle_home'
$env:ANDROID_USER_HOME='D:\DS-AI\BKMeeting-Research\_android_user'
.\gradlew.bat :app:bundleDebug --no-daemon
```

3. For a local debug APK that can run from IDE/emulator without bundletool:

```powershell
$env:JAVA_HOME='D:\dev\jdk-21'
$env:GRADLE_USER_HOME='D:\DS-AI\BKMeeting-Research\_gradle_home'
$env:ANDROID_USER_HOME='D:\DS-AI\BKMeeting-Research\_android_user'
.\gradlew.bat :app:assembleDebug --no-daemon
```

4. The output AAB is:

```text
app/build/outputs/bundle/debug/app-debug.aab
```

## Local install-time testing

For a real device test, use `bundletool` with local testing enabled so install-time asset packs are installed together with the app bundle.

```powershell
java -jar <path-to-bundletool.jar> build-apks `
  --bundle=app/build/outputs/bundle/debug/app-debug.aab `
  --output=app/build/outputs/bundle/debug/app-debug.apks `
  --local-testing

java -jar <path-to-bundletool.jar> install-apks `
  --apks=app/build/outputs/bundle/debug/app-debug.apks
```

## Verified in this repo

The following command was executed successfully in this workspace:

```powershell
$env:JAVA_HOME='D:\dev\jdk-21'
$env:GRADLE_USER_HOME='D:\DS-AI\BKMeeting-Research\_gradle_home'
$env:ANDROID_USER_HOME='D:\DS-AI\BKMeeting-Research\_android_user'
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:bundleDebug --no-daemon
```

The debug APK was checked and contains:

```text
assets/asr_config.json
assets/models/asr/zipformer/fp32/encoder-epoch-20-avg-10.onnx
assets/models/asr/vietasr-finetune/fp32/encoder-epoch-20-avg-1.onnx
assets/models/punctuation/vpcd/bundle_manifest.json
assets/speech/sample-1.mp3
```

It does not contain:

```text
assets/zipformer/...
assets/vietasr-finetune/...
```

The generated AAB was also checked and contains:

```text
modelassets/assets/models/punctuation/vpcd/bundle_manifest.json
modelassets/assets/models/punctuation/vpcd/golden_samples.jsonl
modelassets/assets/models/punctuation/vpcd/model.mobile.onnx
modelassets/assets/models/punctuation/vpcd/tokenizer.decode.onnx
modelassets/assets/models/punctuation/vpcd/tokenizer.encode.onnx
modelassets/assets/models/punctuation/vpcd/tokenizer.from_model_id_map.json
modelassets/assets/models/punctuation/vpcd/tokenizer.to_model_id_map.json
modelassets/assets/models/asr/zipformer/fp32/encoder-epoch-20-avg-10.onnx
modelassets/assets/models/asr/vietasr-finetune/fp32/encoder-epoch-20-avg-1.onnx
```
