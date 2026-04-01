# modelassets

`modelassets` is the install-time Play Asset Delivery pack for model bundles that must ship inside the Android App Bundle.

## Final state

- Pack name: `modelassets`
- Delivery mode: `install-time`
- Current punctuation bundle namespace: `models/punctuation/vpcd`
- The Android runtime now reads the punctuation model only from this bundle contract.
- The old base-app punctuation asset folder is no longer needed for packaging. If it still exists in the workspace, it is ignored at package time by `androidResources.ignoreAssetsPatterns`.

## What was implemented

- Added the `:modelassets` module with `com.android.asset-pack`.
- Wired `:app` to the asset pack through `assetPacks += listOf(":modelassets")`.
- Synced the exported Python bundle into `modelassets/src/main/assets/models/punctuation/vpcd`.
- Added a paired tokenizer-only fixture sync into `app/src/androidTest/assets/postprocess/punctuation/vpcd` for Android parity tests.
- Verified that the generated AAB contains the punctuation bundle inside the asset pack.

## Current bundle contents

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

3. The output AAB is:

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
.\gradlew.bat :app:bundleDebug --no-daemon
```

The generated AAB was checked and contains:

```text
modelassets/assets/models/punctuation/vpcd/bundle_manifest.json
modelassets/assets/models/punctuation/vpcd/golden_samples.jsonl
modelassets/assets/models/punctuation/vpcd/model.mobile.onnx
modelassets/assets/models/punctuation/vpcd/tokenizer.decode.onnx
modelassets/assets/models/punctuation/vpcd/tokenizer.encode.onnx
modelassets/assets/models/punctuation/vpcd/tokenizer.from_model_id_map.json
modelassets/assets/models/punctuation/vpcd/tokenizer.to_model_id_map.json
```
