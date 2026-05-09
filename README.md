# BKMeeting

`BKMeeting` is the Android application workspace for the current on-device ASR and punctuation pipeline.

It already integrates the Python-exported shared model bundles from `python-model-test`, packages them inside the app delivery flow, and runs them through a manifest-driven Android runtime.

## What this repo does today

The app currently supports:

- streaming ASR
- punctuation / capitalization / denormalization post-processing
- install-time bundled model assets
- manifest-driven model loading for the new Python bundle contract
- Android unit tests and instrumentation parity tests

## Current model status

### Punctuation

- active model: `models/punctuation/vpcd`
- runtime contract: shared bundle
- status: working in Android

The punctuation bundle already includes:

- `bundle_manifest.json`
- `model.mobile.onnx`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`
- `golden_samples.jsonl`

Android already:

- stages the bundle from assets into app-local storage
- reads runtime metadata from the manifest
- uses ORT Extensions tokenizer graphs instead of handwritten tokenization logic
- passes Android golden-sample tests

Important clarification:

- `models/punctuation/vpcd` is the working production bundle, and its `model.mobile.onnx` is already the `vpcd_balanced` QNN QDQ artifact from `python-model-test`
- verified 2026-05-09: the asset SHA256 is `DE0EF26794203385B6B5DCC3C65150C5B263A14E548F78F53A02F45B08FDCD37`, byte-identical to `python-model-test/assets/vietnamese-punc-cap-denorm-v1/onnx/vpcd_balanced.onnx`
- the graph contains QDQ nodes (`QuantizeLinear` / `DequantizeLinear`) and `UINT16` / `UINT8` initializers, matching the Python `QUInt16` activation + `QUInt8` weight preset
- this does **not** mean VPCD is already running on Qualcomm NPU
- the VPCD manifest now declares QDQ quantization and QNN-readiness metadata
- the active Android namespace is still the dynamic-shape CPU-safe VPCD bundle
- Python now has a fixed-shape VPCD QNN candidate at `python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128`
- the first VPCD NPU slice should target that fixed-shape punctuation `model.mobile.onnx` session
- tokenizer encode/decode graphs should remain on CPU through ORT Extensions until measurements justify moving them

### Acoustic model

- default model: `models/asr/zipformer/fp32`
- staged quantized candidate: `models/asr/zipformer/qnn_u16u8`
- legacy fallback family: `models/asr/vietasr-finetune/*`

The bundle-backed Zipformer runtime is already working for:

- `zipformer/fp32`
- `zipformer/qnn_u16u8`

Android already:

- reads `bundle_manifest.json`
- stages `encoder.onnx`, `decoder.onnx`, `joiner.onnx`, and `tokens.txt`
- loads tokenizer vocabulary from the staged local file
- uses manifest metadata for fixed-shape bundle handling
- passes Android bundle parity tests

Important clarification:

- `zipformer/qnn_u16u8` is currently a quantized and Android-runnable bundle
- this does **not** mean the model is already running on Qualcomm NPU
- today it still runs through the normal ONNX Runtime Android stack in the app

## Current runtime architecture

### Shared bundle flow

1. `python-model-test` exports a bundle with `bundle_manifest.json`
2. `modelassets` packages that bundle under `models/...`
3. Android resolves the bundle through `com.navis.bkacs.modelbundle`
4. runtime files are copied into `filesDir/<namespace>`
5. ONNX Runtime loads the staged local files from there

This shared flow is already used by:

- `models/punctuation/vpcd`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`

### Fixed-shape Zipformer support

For fixed-shape bundles such as `zipformer/qnn_u16u8`, Android already:

- reads `metadata.fixed_encoder_frames`
- falls back to `metadata.fixed_input_shapes.encoder.x[1]` if needed
- pads encoder features to the fixed frame count
- still passes the real frame count in `x_lens`

This fixes the earlier dimension-mismatch issue for quantized Zipformer bundles.

## Project layout

```text
BKMeeting/
  app/                  # Android application module
  modelassets/          # install-time asset pack containing bundled models
  docs/                 # architecture notes and migration docs
  gradle/               # Gradle wrapper support
```

## Build and test

Run commands from `BKMeeting/`.

### Unit tests

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

### Android instrumentation tests

```bash
./gradlew :app:connectedDebugAndroidTest --no-daemon
```

### Debug APK

```bash
./gradlew :app:assembleDebug --no-daemon
```

### Debug AAB

```bash
./gradlew :app:bundleDebug --no-daemon
```

## What has already been verified

### Punctuation verification

The repo already contains:

- tokenizer parity coverage
- golden output instrumentation coverage
- manifest-driven bundle loading tests

Key Android tests:

- `OrtPunctuationTokenizerParityTest`
- `PunctuationBundleGoldenOutputTest`

### ASR verification

The repo already contains:

- shared bundle manifest tests
- bundle asset resolver tests
- ASR model path resolver tests
- Zipformer bundle parity instrumentation coverage

Key Android test:

- `ZipformerBundleParityTest`

This test already covers:

- bundle-backed `zipformer/fp32`
- bundle-backed `zipformer/qnn_u16u8`
- real sample audio packaged with the app

## How model packaging works today

`modelassets/` is an install-time Play Asset Delivery pack.

In local debug workflows:

- debug builds mirror `modelassets/src/main/assets` into the base debug APK
- this lets the app run directly from the IDE or emulator

In bundle workflows:

- model files stay in the install-time asset pack path

The app always resolves models from the same logical namespace:

- `models/punctuation/vpcd`
- `models/asr/zipformer/fp32`
- `models/asr/zipformer/qnn_u16u8`

So the runtime code stays consistent between debug APK and bundled delivery.

## How to refresh model assets from `python-model-test`

The Python repo is the source of truth for bundle export and verification.

Typical flow:

1. export or quantize the bundle in `python-model-test`
2. verify it there
3. copy the exported files into `BKMeeting/modelassets/src/main/assets/models/...`
4. rebuild the app or rerun instrumentation tests

For exact commands, see:

- `modelassets/README.md`
- `../python-model-test/README.md`

## What is not done yet for Qualcomm NPU

The current app is **not** yet running models on Qualcomm HTP / NPU.

What is still missing:

- a custom ONNX Runtime Android build with QNN Execution Provider
- Qualcomm AI Runtime / QNN SDK integration in the Android native packaging layer
- runtime provider selection for QNN instead of the default ORT Android provider path
- VPCD fixed-shape handling for `model.mobile.onnx`
- proof that inference is really offloaded to HTP rather than silently falling back to CPU
- device-side performance and stability validation on a real Snapdragon target

## Why NPU is not enabled yet

At the moment, the app depends on:

- `com.microsoft.onnxruntime:onnxruntime-android:1.19.2`
- `com.microsoft.onnxruntime:onnxruntime-extensions-android:0.13.0`

That is enough for the current bundle-backed runtime, but it is not the finished Qualcomm NPU stack.

According to the ONNX Runtime QNN documentation:

- Android QNN support requires a custom build
- Android must be built with `--use_qnn static_lib --qnn_home ...`
- HTP backend is the NPU backend
- HTP only supports quantized models
- dynamic shapes must be fixed before QNN HTP execution

This is why the current `zipformer/qnn_u16u8` work matters:

- the model is already quantized
- the bundle already carries fixed-shape metadata
- Android already consumes that fixed-shape contract correctly

VPCD is also part of the NPU target, and the model artifact itself is already quantized:

- Android already runs the VPCD shared bundle correctly on CPU
- Python's default VPCD bundle variant is `vpcd_balanced`
- `modelassets/src/main/assets/models/punctuation/vpcd/model.mobile.onnx` is byte-identical to Python's `vpcd_balanced.onnx`
- the graph is PTQ/QDQ with `QUInt16` activations and `QUInt8` weights
- the manifest now records `metadata.quantization` and `metadata.qnn_readiness`
- Python has prepared `qnn_fixed_1024x128`, a fixed-shape QDQ candidate with `input_ids[1,1024]`, `attention_mask[1,1024]`, `decoder_input_ids[1,128]`, and `decoder_attention_mask[1,128]`
- the missing bridge is Android QNN runtime wiring plus physical HTP validation of that fixed-shape candidate
- first VPCD NPU validation should keep tokenizer graphs on CPU and try QNN HTP for the fixed-shape `model.mobile.onnx`

So both model families are being prepared for NPU, even though the runtime side is not done yet.

## Recommended next steps for Qualcomm NPU

The next phase should cover both `zipformer/qnn_u16u8` and VPCD. Zipformer already carries fixed encoder metadata, and VPCD now has a Python-verified fixed-shape candidate at `python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128`. Android should stage or swap that candidate deliberately during the QNN branch, then validate the fixed-shape VPCD model session on QNN HTP with tokenizer graphs kept on CPU.

### Phase 1: Build the QNN runtime stack

Goal:

- produce a custom Android ONNX Runtime build with QNN EP enabled

Work items:

- obtain Qualcomm AI Runtime / QNN SDK through Qualcomm Package Manager
- build ONNX Runtime Android with QNN support
- package the required QNN / HTP native libraries into the app
- keep the current CPU path intact as a fallback

### Phase 2: Add provider-aware runtime wiring

Goal:

- let BKMeeting create ASR and VPCD sessions with QNN provider options

Work items:

- introduce runtime modes such as `CPU_ONLY`, `AUTO_QNN_HTP_THEN_CPU`, `QNN_HTP_STRICT`, and `QNN_CPU_TEST`
- wire provider options for `QNNExecutionProvider`
- keep bundle loading unchanged
- only change how ONNX Runtime sessions are created
- keep VPCD tokenizer sessions on CPU in the first slice

### Phase 3: Prove real HTP offload

Goal:

- confirm that Zipformer and VPCD model sessions are actually running on Qualcomm NPU

Work items:

- run on a physical supported Snapdragon device
- disable CPU fallback during validation
- fail loudly if the requested component policy cannot run on QNN HTP
- add logs or diagnostics that make provider selection visible

This step is critical because a model can appear to "work" while some or all of it is still falling back to CPU.

### Phase 4: Decide full-offload vs hybrid-offload per model

Recommended default investigation path for Zipformer:

- try `encoder` on QNN HTP first
- keep `decoder` and `joiner` on CPU if needed

Why:

- the encoder is the heaviest component
- decoder and joiner are small, iterative, and may not benefit enough from NPU offload

Only move to full offload if measurements justify it.

Recommended default investigation path for VPCD:

- try `model.mobile.onnx` on QNN HTP first
- keep `tokenizer.encode.onnx` and `tokenizer.decode.onnx` on CPU through ORT Extensions
- only revisit tokenizer placement if profiling shows tokenizer time dominates

### Phase 5: Benchmark and production hardening

Goal:

- decide whether the QNN path is good enough for production

Work items:

- benchmark latency, warm-up cost, memory, and thermals
- compare against the current FP32 CPU path
- benchmark VPCD model-session time separately from tokenizer time
- add session recreation handling for engine-level failures
- keep a robust fallback path to CPU

## Practical NPU acceptance criteria

Do not call Qualcomm NPU support complete until all of these are true:

- app loads `zipformer/qnn_u16u8` with QNN EP on a real Snapdragon device
- app loads the fixed-shape VPCD `qnn_fixed_1024x128` model session with QNN EP on a real Snapdragon device, or documents the precise provider/graph blocker
- CPU fallback can be disabled during validation
- inference still completes correctly on the Android golden samples
- the app can clearly distinguish QNN mode from CPU mode
- measured latency or efficiency is meaningfully better than the current path
- fallback to CPU still works when QNN is unavailable

## Recommended scope for the next implementation cycle

If work starts on NPU next, the recommended first target is:

- `zipformer/qnn_u16u8`
- VPCD fixed-shape candidate `python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128` staged into the selected Android namespace, tokenizer graphs on CPU
- physical Snapdragon device only
- QNN HTP validation path
- CPU fallback preserved for both ASR and VPCD
- tokenizer graphs for VPCD remain CPU in the first implementation cycle

That is the smallest useful slice that proves whether the current quantized Zipformer bundle and the fixed-shape VPCD QDQ candidate can actually become Qualcomm NPU paths in production.

## Related docs

- `docs/asr-postprocess-design.md`
- `docs/postprocess/README.md`
- `docs/plans/2026-05-09-asr-vpcd-qnn-npu-runtime-fallback.md`
- `docs/qnn-device-validation.md`
- `docs/qnn-runtime-build.md`
- `modelassets/README.md`
- `../python-model-test/README.md`

## External references

- ONNX Runtime QNN Execution Provider documentation:
  - <https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html>
- ONNX Runtime Android build documentation:
  - <https://onnxruntime.ai/docs/build/android.html>
- ONNX Runtime execution provider build flags:
  - <https://onnxruntime.ai/docs/build/eps.html>
