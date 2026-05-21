# AI Hub Precompiled ONNX Android Integration Results

Date: 2026-05-20

## Delivered

- Added Android-ready AI Hub bundle synthesis at `python-model-test/src/aihub/android_bundle.py`.
- Materialized real Step 6 bundles from the retained Step 5 deployment packages:
  - `python-model-test/build/aihub/android_bundle/zipformer/20260519-6pm`
  - `python-model-test/build/aihub/android_bundle/vpcd/20260519-6pm`
- Synced both bundles into BKMeeting asset namespaces:
  - `bkmeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx`
  - `bkmeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx`
- Extended Android bundle/runtime contract support with:
  - `AiHubIoContract`
  - staged `io_contract.json` resolution
  - staged `model.bin` external-data awareness
  - provider assignment for precompiled AI Hub lanes
  - typed input narrowing for `truncate_64bit_io`
- Kept the existing QDQ lanes intact:
  - `models/asr/zipformer/qnn_u16u8`
  - `models/punctuation/vpcd/qnn_fixed_1024x128`

## Runtime Behavior

- `zipformer/precompiled_qnn_onnx`
  - compiled encoder lane
  - decoder and joiner remain CPU-side
  - Android narrows `x_lens` to `int32` when `io_contract.json` requires it
- `vpcd/precompiled_qnn_onnx`
  - compiled model-session lane
  - tokenizer encode/decode remain CPU-side
  - Android narrows model-session integer inputs to `int32` when `io_contract.json` requires it

## Verification

Python:

- `python -m pytest test/test_aihub_android_bundle.py -v --basetemp .pytest_tmp`
  - `3 passed`
- `python -m pytest test/test_sync_android_bundle.py -k precompiled_qnn_onnx -v --basetemp .pytest_tmp_sync`
  - `2 passed, 2 deselected`

BKMeeting:

- `.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon`
  - `BUILD SUCCESSFUL`
- `.\gradlew.bat :app:testDebugUnitTest --no-daemon`
  - `BUILD SUCCESSFUL`
- `.\gradlew.bat :app:assembleDebug --no-daemon`
  - `BUILD SUCCESSFUL`
- `.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon`
  - `BUILD SUCCESSFUL`
- `.\gradlew.bat :app:bundleDebug --no-daemon`
  - `BUILD SUCCESSFUL`

Focused JVM coverage also passed for:

- `com.navis.bkacs.modelbundle.*`
- `AsrModelCatalogTest`
- `PunctuationModelCatalogTest`
- `AsrProviderAssignmentTest`
- `PunctuationProviderAssignmentTest`
- `ModelPathResolverJavaTest`
- `PunctuationModelPathResolverTest`
- `ZipformerEncoderInputPreparerTest`
- `PunctuationInferenceEngineTest`

## Notes

- The first sync attempt was raced against bundle materialization when run in parallel; rerunning sync after synthesis resolved it.
- On Windows, concurrent pytest runs cannot share the same `--basetemp`; separate temp roots were used for the Python verification sweep.
- `assembleDebugAndroidTest` initially failed because Android instrumentation code still used the shorter `ResolvedModelPaths` constructor. Backward-compatible overloads were restored, then the build passed.

## Boundary

This phase proves that the AI Hub precompiled ONNX lane is integrated into the Android asset/runtime surface and passes local packaging verification.

It does not by itself prove:

- real Snapdragon HTP execution
- strict device success on Qualcomm hosted or local hardware
- production promotion over the retained QDQ lanes
