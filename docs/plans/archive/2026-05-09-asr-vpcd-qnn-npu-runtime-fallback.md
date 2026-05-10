# ASR And VPCD QNN NPU Runtime Fallback Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enable BKMeeting to run both the staged `zipformer/qnn_u16u8` ASR bundle and the VPCD punctuation model through Qualcomm QNN HTP/NPU when available, and fall back to the existing CPU ONNX Runtime path when QNN/HTP is unavailable or fails validation.

**Architecture:** Keep the Python-exported shared bundle contract as the handoff boundary for both model families. Add a provider-aware Android session layer that can be reused by ASR and punctuation: ASR continues to stage encoder/decoder/joiner/tokens and VPCD continues to stage `model.mobile.onnx` plus tokenizer graphs, while ONNX Runtime session creation can choose CPU or QNN HTP per model component. Production `AUTO` mode must attempt QNN only for quantized/fixed-shape runtime artifacts, fail closed for silent partial offload during validation, and fall back to a full CPU session set if the mobile device has no usable NPU path.

**Tech Stack:** Android Java, Gradle/Kotlin DSL, ONNX Runtime Android custom AAR, ONNX Runtime QNN Execution Provider, Qualcomm AI Runtime / QNN SDK, ONNX Runtime Extensions, JUnit4, Android instrumentation tests, `python-model-test` bundle verification.

---

## Preparation Status

Updated 2026-05-09:

- Python-side VPCD fixed-shape preflight is ready for Android deploy handoff.
- BKMeeting now has `docs/qnn-runtime-build.md` and `app/libs/README.md` placeholders for the custom ORT QNN runtime package.
- The Android deploy phase should start with a namespace decision for `qnn_fixed_1024x128`, then build/package the custom QNN-enabled ORT runtime, then wire provider-aware sessions.
- Physical Snapdragon HTP execution is still untested and remains the hard gate before any production QNN claim.

Updated 2026-05-10:

- Zipformer `qnn_u16u8` no longer uses exact transcript parity with the FP32 reference as a blocking runtime gate. Small quantization-induced transcript drift is accepted if the bundle is runnable, does not produce decode errors, emits a non-empty/usable transcript, and is benchmarked before promotion.
- VPCD remains stricter than Zipformer for this phase: the fixed-shape `qnn_fixed_1024x128` candidate has Python QNN preflight and reference-vs-candidate parity coverage, and it is the only VPCD model-session target for strict HTP validation.
- Canonical local Zipformer artifact locations are now `python-model-test/build/model_bundle/zipformer/fp32` for the FP32 reference and `python-model-test/build/model_bundle/zipformer/qnn_u16u8` for the quantized candidate.
- BKMeeting now has provider-aware runtime scaffolding for `CPU_ONLY`, `AUTO_QNN_HTP_THEN_CPU`, `QNN_HTP_STRICT`, and `QNN_CPU_TEST`, including ASR/punctuation provider assignment, diagnostics, and AUTO CPU fallback.
- The fixed-shape VPCD candidate is staged under `modelassets/src/main/assets/models/punctuation/vpcd/qnn_fixed_1024x128` with Android manifest namespace `models/punctuation/vpcd/qnn_fixed_1024x128`; the dynamic `models/punctuation/vpcd/vpcd_balanced` namespace remains the CPU-safe baseline in `modelassets`.
- The Maven ONNX Runtime Android dependency still does not expose QNN session registration. Strict or real HTP validation remains blocked until a custom QNN-enabled ONNX Runtime Android AAR and native QNN libraries are installed.
- The next execution plan is `docs/plans/2026-05-10-qnn-runtime-package-device-validation.md`. Use that plan for the custom ORT QNN package, native library packaging, AUTO fallback instrumentation, physical Snapdragon strict HTP validation, benchmark, and promotion decision.

## Current Progress Readout

### `python-model-test`

- Shared `model_bundle` export and verification already exist for `vpcd` and `zipformer`.
- `vpcd` FP32 bundle export, tokenizer graph export, and bundle verification already exist and are consumed by BKMeeting.
- `vpcd` balanced quantization exists today as a QNN QDQ `uint16u8` ONNX artifact, and the active BKMeeting `models/punctuation/vpcd/vpcd_balanced/model.mobile.onnx` asset is byte-identical to Python's `vpcd_balanced.onnx`.
- The active VPCD bundle manifest now declares `metadata.quantization` and `metadata.qnn_readiness`. It intentionally records `fixed_shapes = false` / `fixed_shapes_ready = false` because the active CPU-safe namespace still uses the symbolic dynamic-shape model.
- Python has prepared a fixed-shape VPCD QNN candidate at `build/model_bundle/vpcd/qnn_fixed_1024x128` with `model_variant = vpcd_balanced_fixed_1024x128`, fixed inputs `[1,1024]` and `[1,128]`, QNN preflight passed, and model SHA256 `3A54567924281D472C8B271E0D5FCCB59652DF0C05A7A6D9CC586E17AB9888CA`.
- `zipformer/fp32` is the Python reference bundle.
- `zipformer/qnn_u16u8` is already exported as a quantized QDQ candidate bundle.
- Exact transcript parity between `zipformer/qnn_u16u8` and `zipformer/fp32` is not required for the QNN runtime phase. The accepted gate is runtime viability plus device-side QNN HTP proof and benchmark evidence.
- The quantized candidate manifest declares fixed shapes:
  - `metadata.fixed_encoder_frames = 2009`
  - `metadata.fixed_input_shapes.encoder.x = [1, 2009, 80]`
  - `metadata.quantization.format = "QDQ"`
  - `metadata.quantization.activation_type = "quint16"`
  - `metadata.quantization.weight_type = "quint8"`
- Python smoke tests can run bundles through `--bundle-manifest`.
- Actual QNN HTP/NPU execution is not implemented in Python or Android yet.

### `BKMeeting`

- `models/punctuation/vpcd/vpcd_balanced`, `models/asr/zipformer/fp32`, and `models/asr/zipformer/qnn_u16u8` are staged through baseline `modelassets`; `models/punctuation/vpcd/qnn_fixed_1024x128` is staged through `modelassets`.
- Android already copies bundle artifacts into app-local storage through `ModelBundleAssetResolver`.
- VPCD punctuation already runs end to end on Android through ONNX Runtime CPU sessions and ORT Extensions tokenizer sessions.
- `StreamingInferenceEngine` already loads `tokens.txt` from `ModelPathResolver.ResolvedModelPaths`.
- `ZipformerEncoderInputPreparer` already reads fixed-shape metadata and pads encoder features for `qnn_u16u8`.
- `ZipformerBundleParityTest` covers the FP32 CPU-backed parity path and keeps the `qnn_u16u8` Android test to runnable/no-decode-error/non-empty transcript assertions instead of exact FP32 transcript parity.
- `OnnxSessionManager` and `PunctuationOnnxSessionManager` now create provider-aware ONNX Runtime sessions and can recreate CPU sessions if AUTO QNN creation fails.
- `OrtTokenizerSessionManager` remains CPU-only by policy.
- `DefaultOrtSessionOptionsConfigurer` invokes QNN registration by reflection when a QNN-capable ORT build exposes it; with the current Maven ORT dependency, QNN requests fail clearly and AUTO mode falls back to CPU.
- `app/build.gradle.kts` still depends on Maven `com.microsoft.onnxruntime:onnxruntime-android:1.19.2`; this is not the custom Android QNN EP runtime.

### Important Cleanup Gate

Cleanup gate completed 2026-05-10: the staged FP32 Zipformer manifest now matches `model_name = "zipformer/fp32"`, `model_variant = "fp32"`, and `asset_namespace = "models/asr/zipformer/fp32"`.

Also verify the VPCD model status before physical QNN validation starts. This has now been checked: the active Android namespace `models/punctuation/vpcd/vpcd_balanced` already contains the `vpcd_balanced` PTQ/QDQ model (`QUInt16` activations + `QUInt8` weights), and the fixed-shape `qnn_fixed_1024x128` candidate is staged under `modelassets` for strict QNN HTP validation.

## Scope Lock

In scope:

- Add Android runtime provider selection for ASR and VPCD punctuation model sessions.
- Support these runtime modes:
  - `CPU_ONLY`
  - `AUTO_QNN_HTP_THEN_CPU`
  - `QNN_HTP_STRICT`
  - `QNN_CPU_TEST`
- Use `zipformer/qnn_u16u8` and the fixed-shape VPCD `qnn_fixed_1024x128` QDQ model as the NPU targets.
- Keep the active dynamic VPCD `models/punctuation/vpcd/vpcd_balanced` bundle as the CPU-safe baseline; use the separate fixed-shape namespace `models/punctuation/vpcd/qnn_fixed_1024x128` from `modelassets` for QNN validation.
- Keep `zipformer/fp32` as the safe CPU reference path.
- Treat Zipformer quantized transcript drift as acceptable within this runtime phase. Do not block QNN wiring solely because `verify.model_bundle --reference-bundle ... --candidate-bundle ...` reports small text mismatches.
- Keep VPCD tokenizer graphs CPU-only in the first slice; the punctuation `model.mobile.onnx` session is the only VPCD QNN target.
- Keep ORT Extensions tokenizer encode/decode graphs on CPU unless there is a later, measured reason to move them.
- Add diagnostics so logs and tests can prove whether QNN or CPU was selected.
- Add strict validation mode that disables ORT CPU fallback inside QNN sessions.

Out of scope:

- Re-quantizing Zipformer solely to remove small FP32 transcript drift.
- Defining a final Zipformer accuracy metric beyond the current runnable/no-decode-error/manual-acceptance gate; production promotion still requires benchmark and device validation evidence.
- Moving VPCD tokenizer graphs to NPU.
- Changing the shared Python bundle manifest schema beyond metadata fields already supported by the bundle contract.
- Replacing the ASR decoder algorithm.
- Making QNN the default app startup path before physical-device validation passes.

## Runtime Policy

Recommended MVP policy:

- `CPU_ONLY`: use the current ORT Android CPU behavior for all sessions.
- `AUTO_QNN_HTP_THEN_CPU`: try to create QNN HTP sessions for QNN-capable artifacts in `zipformer/qnn_u16u8` and the fixed-shape VPCD QDQ candidate; if QNN libraries, provider registration, device support, or graph validation fails, close any partial sessions and recreate those model sessions on CPU.
- `QNN_HTP_STRICT`: try QNN HTP with `session.disable_cpu_ep_fallback = 1`; if any requested QNN session cannot be created, fail the test/run instead of silently running CPU.
- `QNN_CPU_TEST`: use QNN CPU backend only as an integration sanity check for provider wiring, not as production acceleration.

Component policy:

- ASR first production slice: try QNN HTP for the Zipformer encoder and keep decoder/joiner on CPU unless full-offload validation proves decoder and joiner are stable on HTP.
- ASR output acceptance for the quantized Zipformer bundle is not exact FP32 parity. The first runtime gate is: session creation succeeds or falls back cleanly, decode does not return a `Decode error:`, transcript is non-empty/usable, diagnostics show selected provider, and benchmark data justifies any production promotion.
- ASR validation slice: add a separate strict test mode that attempts full `encoder + decoder + joiner` QNN HTP offload and records whether it passes.
- VPCD first production slice: try QNN HTP only for the fixed-shape punctuation `model.mobile.onnx` session; keep `tokenizer.encode.onnx` and `tokenizer.decode.onnx` on CPU through ORT Extensions.
- If Zipformer encoder-only QNN passes but full-offload fails, document the measured hybrid result before promoting it.
- If VPCD model-session QNN passes but tokenizer movement is not measured, keep tokenizers on CPU.

Fallback rule:

- Fallback is model-session-level, not silent graph-level fallback. If QNN HTP cannot be used as requested, recreate the affected ASR or VPCD session set with CPU options and emit a clear diagnostic such as `domain=asr requested=AUTO_QNN_HTP_THEN_CPU selected=CPU_ONLY fallbackReason=<reason>` or `domain=punctuation requested=AUTO_QNN_HTP_THEN_CPU selected=CPU_ONLY fallbackReason=<reason>`.

## External Runtime Facts To Preserve

- ONNX Runtime QNN EP supports Android and Windows Qualcomm Snapdragon targets.
- Android QNN builds require a custom ORT build with `--use_qnn static_lib --qnn_home ...`.
- QNN HTP is the NPU backend and requires quantized models.
- QNN EP does not support dynamic shapes; the model inputs must be fixed.
- Java `OrtSession.SessionOptions` has `addQnn(Map<String, String>)`.
- ORT CPU EP is the default fallback unless disabled; strict validation should set `session.disable_cpu_ep_fallback = 1`.

References:

- ONNX Runtime QNN EP: https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html
- ONNX Runtime Android build: https://onnxruntime.ai/docs/build/android.html
- ONNX Runtime build with QNN EP: https://onnxruntime.ai/docs/build/eps.html
- Java `OrtSession.SessionOptions`: https://onnxruntime.ai/docs/api/java/ai/onnxruntime/OrtSession.SessionOptions.html

## Planned File Map

### Python Preflight

- Read only: `../python-model-test/README.md`
- Read only: `../python-model-test/src/model_bundle/README.md`
- Read only: `../python-model-test/src/quantize/README.md`
- Read only: `../python-model-test/src/verify/README.md`
- Optional regenerate: `../python-model-test/build/model_bundle/zipformer/fp32/...`
- Optional regenerate: `../python-model-test/build/model_bundle/zipformer/qnn_u16u8/...`
- Optional regenerate: `../python-model-test/build/model_bundle/vpcd/vpcd_balanced/...`
- Verify/read: `../python-model-test/build/model_bundle/vpcd/vpcd_balanced/...`
- Verify/read: `../python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128/bundle_manifest.json`
- Verify/read: `../python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128/qnn_preflight_report.json`
- Verify/read: `../python-model-test/docs/qnn-preflight-results.md`
- Test if needed: `../python-model-test/test/test_vpcd_bundle.py`
- Test if needed: `../python-model-test/test/test_vpcd_qnn_candidate.py`
- Test if needed: `../python-model-test/test/test_qnn_preflight.py`

### Android Runtime Config

- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrExecutionMode.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrRuntimeConfig.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java` if missing or insufficient.

### Android Provider-Aware Session Layer

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`
- Keep CPU-only unless later measured: `app/src/main/java/com/navis/bkacs/postprocess/tokenizer/OrtTokenizerSessionManager.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/OrtSessionOptionsFactory.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/OrtSessionOptionsConfigurer.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrProviderAssignment.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrRuntimeDiagnostics.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/QnnProviderOptions.java`
- Optionally rename/generalize before implementation: `app/src/main/java/com/navis/bkacs/runtime/OrtSessionOptionsFactory.java`
- Optionally rename/generalize before implementation: `app/src/main/java/com/navis/bkacs/runtime/QnnProviderOptions.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/runtime/OrtSessionOptionsFactoryTest.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/runtime/AsrProviderAssignmentTest.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/model/OnnxSessionManagerTest.java`
- Test: `app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManagerTest.java`

### Android Pipeline Wiring

- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java` only if diagnostics need to be surfaced from the session manager.
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java` only if the runtime mode should be visible in UI state.
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java` only if adding a compact runtime status.

### Android Native Runtime Packaging

- Modify: `app/build.gradle.kts`
- Create: `app/libs/README.md`
- Optional add local binary: `app/libs/onnxruntime-qnn-android.aar`
- Optional add native libs: `app/src/main/jniLibs/arm64-v8a/*.so`
- Create: `docs/qnn-runtime-build.md`
- Modify: `docs/qnn-device-validation.md`

### Android Tests

- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationBundleGoldenOutputTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnRuntimeFallbackInstrumentationTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnHtpStrictDeviceTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnRuntimeFallbackInstrumentationTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnHtpStrictDeviceTest.java`
- Optional create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/ZipformerQnnBenchmarkTest.java`
- Optional create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnBenchmarkTest.java`

### Docs

- Modify: `README.md`
- Modify: `modelassets/README.md`
- Modify: `docs/asr-postprocess-design.md`
- Modify: this plan as tasks complete.

## Task 1: Preflight The Current Bundles

**Files:**

- Read: `../python-model-test/build/model_bundle/zipformer/fp32/bundle_manifest.json`
- Read: `../python-model-test/build/model_bundle/zipformer/qnn_u16u8/bundle_manifest.json`
- Read: `../python-model-test/build/model_bundle/vpcd/vpcd_balanced/bundle_manifest.json`
- Read: `../python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128/bundle_manifest.json`
- Read: `../python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128/qnn_preflight_report.json`
- Read: `modelassets/src/main/assets/models/asr/zipformer/fp32/bundle_manifest.json`
- Read: `modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/bundle_manifest.json`
- Read: `modelassets/src/main/assets/models/punctuation/vpcd/vpcd_balanced/bundle_manifest.json`
- Optional modify: `modelassets/src/main/assets/models/punctuation/vpcd/vpcd_balanced/bundle_manifest.json`
- Optional modify: `modelassets/src/main/assets/models/asr/zipformer/fp32/bundle_manifest.json`

- [x] **Step 1: Verify Python bundle commands still pass**

Run from `../python-model-test`:

```powershell
python -m verify.model_bundle --project zipformer --model-dir assets/zipformer --bundle-dir build/model_bundle/zipformer/fp32
python -m verify.model_bundle --project zipformer --reference-bundle build/model_bundle/zipformer/fp32 --candidate-bundle build/model_bundle/zipformer/qnn_u16u8
python -m verify.model_bundle --project vpcd --model-dir assets/vietnamese-punc-cap-denorm-v1 --bundle-dir build/model_bundle/vpcd/vpcd_balanced
python -m verify.model_bundle --project vpcd --model-dir assets/vietnamese-punc-cap-denorm-v1 --bundle-dir build/model_bundle/vpcd/qnn_fixed_1024x128
python -m verify.model_bundle --project vpcd --reference-bundle build/model_bundle/vpcd/vpcd_balanced --candidate-bundle build/model_bundle/vpcd/qnn_fixed_1024x128
python -m verify.qnn_preflight --project vpcd --bundle-dir build/model_bundle/vpcd/qnn_fixed_1024x128 --output build/model_bundle/vpcd/qnn_fixed_1024x128/qnn_preflight_report.json
```

Expected: Zipformer FP32 bundle verification passes. Zipformer quantized candidate verification may report transcript mismatches against FP32; record the mismatch count and confirm the candidate remains runnable rather than treating exact parity as a blocker. VPCD commands report tokenizer encode/decode sample parity, reference-vs-candidate parity, and `"passed": true` in the QNN preflight report.

- [x] **Step 2: Smoke-test the quantized candidate in bundle-manifest mode**

Run from `../python-model-test`:

```powershell
python -m test.test_acoustic_model_onnx --bundle-manifest build/model_bundle/zipformer/qnn_u16u8/bundle_manifest.json --audio-file assets/speech/sample-2.wav
```

Expected: no ONNX Runtime error, output does not start with `Decode error:`, token count is non-zero, and transcript drift is reviewed as acceptable for the quantized runtime candidate.

- [x] **Step 3: Smoke-test the active VPCD bundle in bundle-manifest mode**

Run from `../python-model-test`:

```powershell
python -m test.test_punctuation_model_onnx --bundle-manifest build/model_bundle/vpcd/vpcd_balanced/bundle_manifest.json --text "hom nay la buoi nham chuc cua toi phuoc thanh"
```

Expected: no ONNX Runtime error and punctuation output is produced through the manifest-backed VPCD runtime. This keeps proving the CPU fallback/reference path before the fixed-shape candidate is staged into Android.

- [x] **Step 4: Verify and document the active VPCD QDQ model**

Verified on 2026-05-09:

```text
BKMeeting modelassets VPCD SHA256:
DE0EF26794203385B6B5DCC3C65150C5B263A14E548F78F53A02F45B08FDCD37

byte-identical Python source:
python-model-test/assets/vietnamese-punc-cap-denorm-v1/onnx/vpcd_balanced.onnx

graph evidence:
QuantizeLinear=329, DequantizeLinear=513, UINT16 initializers=329, UINT8 initializers=368
```

Expected: implementation work treats `models/punctuation/vpcd/vpcd_balanced/model.mobile.onnx` as the VPCD QDQ target. Add a separate namespace only if later release isolation needs it.

- [x] **Step 5: Add VPCD manifest readiness metadata and document the fixed-shape handoff**

The active VPCD bundle already contains:

```text
bundle_manifest.json
model.mobile.onnx
tokenizer.encode.onnx
tokenizer.decode.onnx
tokenizer.to_model_id_map.json
tokenizer.from_model_id_map.json
golden_samples.jsonl
```

Manifest metadata should be extended, or a validation doc should explicitly record why it cannot be extended yet:

```json
"quantization": {
  "format": "QDQ",
  "activation_type": "quint16",
  "weight_type": "quint8"
}
```

The active Android ONNX model inputs are still symbolic. The manifest records this through `metadata.quantization.fixed_shapes = false` and `metadata.qnn_readiness.fixed_shapes_ready = false` because the active namespace remains the CPU-safe reference.

For NPU deployment, use the Python fixed-shape candidate:

```text
../python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128
model variant: vpcd_balanced_fixed_1024x128
model SHA256: 3A54567924281D472C8B271E0D5FCCB59652DF0C05A7A6D9CC586E17AB9888CA
fixed inputs: input_ids[1,1024], attention_mask[1,1024], decoder_input_ids[1,128], decoder_attention_mask[1,128]
```

Before strict HTP validation, the Android QNN branch must choose whether to replace `models/punctuation/vpcd/vpcd_balanced` with this fixed-shape candidate or stage a separate fixed-shape namespace. If HTP rejects this candidate, write the provider or graph error into `docs/qnn-device-validation.md` and keep CPU fallback intact.

- [x] **Step 6: Choose the VPCD fixed-shape Android namespace**

Chosen staging path: sync `../python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128` into `modelassets/src/main/assets/models/punctuation/vpcd/qnn_fixed_1024x128` with `python -m tools.sync_android_bundle --project vpcd --variant qnn_fixed_1024x128 --bkmeeting-root ../BKMeeting --overwrite`, keeping the dynamic CPU-safe bundle in baseline `modelassets`.

Expected: the active CPU-safe dynamic bundle is not accidentally overwritten outside the QNN deploy branch.

- [ ] **Step 7: Normalize the FP32 Android manifest namespace if needed**

If the staged Android FP32 manifest drifts again, refresh it with `python -m tools.sync_android_bundle --project zipformer --variant fp32 --bkmeeting-root ../BKMeeting --overwrite`.

Expected: `bundle_manifest.json` under the Android `fp32` folder names the `fp32` namespace.

- [x] **Step 8: Run current Android CPU-backed tests before runtime changes**

Run from `BKMeeting`:

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.PunctuationBundleGoldenOutputTest --no-daemon
```

Expected: unit tests pass, `ZipformerBundleParityTest` passes on the existing CPU path, and `PunctuationBundleGoldenOutputTest` passes on the existing CPU path.

- [ ] **Step 9: Commit**

```powershell
git add modelassets/src/main/assets/models/asr/zipformer/fp32/bundle_manifest.json
git commit -m "chore: prepare zipformer and vpcd qnn bundle preflight"
```

If Python-side VPCD bundle work changed `python-model-test`, commit those files separately inside that repo. Skip commit if the preflight phase found no changes.

## Task 2: Build And Package ONNX Runtime With QNN EP

**Files:**

- Create: `docs/qnn-runtime-build.md`
- Create: `app/libs/README.md`
- Optional create: `app/libs/onnxruntime-qnn-android.aar`
- Optional create: `app/src/main/jniLibs/arm64-v8a/*.so`
- Modify: `app/build.gradle.kts`

- [x] **Step 1: Document the local QNN SDK and Android toolchain paths**

Write `docs/qnn-runtime-build.md` with placeholders for:

```text
QNN_SDK_PATH=<Qualcomm AI Runtime / QNN SDK install>
ANDROID_SDK_PATH=<Android SDK>
ANDROID_NDK_PATH=<Android NDK>
ANDROID_ABI=arm64-v8a
ANDROID_API=33 or higher
```

Expected: the doc says the app currently uses standard Maven ORT, not QNN-enabled ORT.

- [ ] **Step 2: Build a custom Android ORT AAR with QNN**

Run from an ONNX Runtime source checkout, not from BKMeeting:

```powershell
.\build.bat --build_shared_lib --android --config Release --parallel --use_qnn static_lib --qnn_home $env:QNN_SDK_PATH --android_sdk_path $env:ANDROID_SDK_PATH --android_ndk_path $env:ANDROID_NDK_PATH --android_abi arm64-v8a --android_api 33 --cmake_generator Ninja --build_dir build\Android
```

Expected: an Android AAR appears under the ORT build output, usually `build\Android\java\build\android\outputs\aar`.

- [ ] **Step 3: Copy the custom AAR into BKMeeting local libs**

Place the custom AAR at:

```text
app/libs/onnxruntime-qnn-android.aar
```

Expected: the file exists locally. Decide before commit whether binary artifacts should be checked in or distributed outside git.

- [ ] **Step 4: Package required Qualcomm native libraries**

Inspect the QNN SDK Android target libraries and copy only the required `arm64-v8a` runtime libraries into:

```text
app/src/main/jniLibs/arm64-v8a/
```

Expected: `libQnnHtp.so` or the SDK-equivalent HTP backend library is packaged, plus all required dependencies discovered from the SDK docs and `readelf`/dependency inspection.

- [ ] **Step 5: Switch Gradle to the local QNN-enabled ORT artifact**

Modify `app/build.gradle.kts`:

```kotlin
dependencies {
    implementation(files("libs/onnxruntime-qnn-android.aar"))
    implementation("com.microsoft.onnxruntime:onnxruntime-extensions-android:0.13.0")
}
```

Remove or guard the Maven `com.microsoft.onnxruntime:onnxruntime-android:1.19.2` dependency so the app does not package two incompatible ORT runtimes.

Expected: Gradle resolves exactly one ORT Android runtime.

- [ ] **Step 6: Build the app with packaged native libraries**

Run:

```powershell
.\gradlew.bat :app:assembleDebug --no-daemon
```

Expected: APK builds and includes the custom ORT runtime and QNN native libraries for `arm64-v8a`.

- [ ] **Step 7: Commit**

```powershell
git add app/build.gradle.kts app/libs/README.md docs/qnn-runtime-build.md
git add app/libs/onnxruntime-qnn-android.aar app/src/main/jniLibs/arm64-v8a
git commit -m "build: package qnn-enabled onnxruntime for android"
```

Adjust the `git add` list if binary artifacts are intentionally kept outside git.

## Task 3: Add Runtime Mode Config

**Files:**

- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrExecutionMode.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrRuntimeConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfig.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/api/AsrConfigLoader.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigTest.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/api/AsrConfigLoaderTest.java`

- [x] **Step 1: Write failing defaults tests**

Add assertions:

```java
Assert.assertEquals(AsrExecutionMode.CPU_ONLY, config.runtime.executionMode);
Assert.assertEquals("htp", config.runtime.qnnBackendType);
Assert.assertTrue(config.runtime.disableCpuFallbackInsideQnn);
```

Expected: tests fail until `AsrConfig` exposes `runtime`.

- [x] **Step 2: Add runtime mode enum**

Create:

```java
package com.navis.bkacs.asr.runtime;

public enum AsrExecutionMode {
    CPU_ONLY,
    AUTO_QNN_HTP_THEN_CPU,
    QNN_HTP_STRICT,
    QNN_CPU_TEST
}
```

- [x] **Step 3: Add runtime config value object**

Create:

```java
package com.navis.bkacs.asr.runtime;

public final class AsrRuntimeConfig {
    public final AsrExecutionMode executionMode;
    public final String qnnBackendType;
    public final boolean disableCpuFallbackInsideQnn;
    public final String htpPerformanceMode;
    public final boolean enableProfiling;

    public AsrRuntimeConfig() {
        this(AsrExecutionMode.CPU_ONLY, "htp", true, "balanced", false);
    }

    public AsrRuntimeConfig(
            AsrExecutionMode executionMode,
            String qnnBackendType,
            boolean disableCpuFallbackInsideQnn,
            String htpPerformanceMode,
            boolean enableProfiling
    ) {
        this.executionMode = executionMode == null ? AsrExecutionMode.CPU_ONLY : executionMode;
        this.qnnBackendType = qnnBackendType == null || qnnBackendType.trim().isEmpty() ? "htp" : qnnBackendType;
        this.disableCpuFallbackInsideQnn = disableCpuFallbackInsideQnn;
        this.htpPerformanceMode = htpPerformanceMode == null || htpPerformanceMode.trim().isEmpty() ? "balanced" : htpPerformanceMode;
        this.enableProfiling = enableProfiling;
    }
}
```

- [x] **Step 4: Thread `AsrRuntimeConfig` into `AsrConfig`**

Add `public final AsrRuntimeConfig runtime;` to `AsrConfig`, update constructors, and preserve the old constructor as a delegating overload where possible.

Expected: existing call sites compile without manually passing runtime config.

- [x] **Step 5: Parse runtime config from `asr_config.json`**

Support:

```json
{
  "runtime": {
    "executionMode": "AUTO_QNN_HTP_THEN_CPU",
    "qnnBackendType": "htp",
    "disableCpuFallbackInsideQnn": true,
    "htpPerformanceMode": "balanced",
    "enableProfiling": false
  }
}
```

Expected: unknown or missing values fall back to `CPU_ONLY`.

- [x] **Step 6: Run tests**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Expected: config tests pass.

- [ ] **Step 7: Commit**

```powershell
git add app/src/main/java/com/navis/bkacs/asr/api app/src/main/java/com/navis/bkacs/asr/runtime app/src/test/java/com/navis/bkacs/asr/api
git commit -m "feat: add asr runtime execution mode config"
```

## Task 4: Add Provider Assignment And Session Option Factory

**Files:**

- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrProviderAssignment.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/QnnProviderOptions.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/OrtSessionOptionsConfigurer.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/OrtSessionOptionsFactory.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/runtime/AsrProviderAssignmentTest.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/runtime/OrtSessionOptionsFactoryTest.java`

- [x] **Step 1: Write failing provider assignment tests**

Cover:

```java
// CPU_ONLY -> encoder CPU, decoder CPU, joiner CPU
// AUTO_QNN_HTP_THEN_CPU + zipformer/qnn_u16u8 -> encoder QNN_HTP, decoder CPU, joiner CPU
// AUTO_QNN_HTP_THEN_CPU + zipformer/fp32 -> all CPU
// QNN_HTP_STRICT + zipformer/qnn_u16u8 -> all QNN_HTP for validation mode
// AUTO_QNN_HTP_THEN_CPU + VPCD qnn_fixed_1024x128 -> punctuation model QNN_HTP, tokenizer CPU
// AUTO_QNN_HTP_THEN_CPU + active dynamic VPCD without fixed-shape readiness -> punctuation model CPU, tokenizer CPU
```

Expected: tests fail until assignment logic exists.

- [x] **Step 2: Add provider assignment model**

Implement a small immutable type that records:

```text
requestedMode
modelName
encoderProvider
decoderProvider
joinerProvider
punctuationModelProvider
tokenizerProvider
strictQnn
```

Expected: assignment can be derived without touching ONNX Runtime and can represent both ASR and punctuation domains.

- [x] **Step 3: Add QNN provider options builder**

Implement options for HTP:

```text
backend_type=htp
htp_performance_mode=<config.htpPerformanceMode>
profiling_level=basic or off
```

For QNN CPU test:

```text
backend_type=cpu
```

Expected: provider options are plain string maps and unit-testable.

- [x] **Step 4: Add a configurer wrapper around `SessionOptions.addQnn`**

Create:

```java
package com.navis.bkacs.asr.runtime;

import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.util.Map;

public interface OrtSessionOptionsConfigurer {
    void addQnn(OrtSession.SessionOptions options, Map<String, String> providerOptions) throws OrtException;
}
```

Default implementation calls `options.addQnn(providerOptions)`. Tests can use a fake implementation so unit tests do not need native QNN libraries.

- [x] **Step 5: Add session options factory**

Factory responsibilities:

- Set optimization level.
- Set thread counts.
- Add `session.disable_cpu_ep_fallback = 1` when strict QNN is requested.
- Add QNN provider before CPU when the component is assigned to QNN.
- Leave CPU-only options exactly equivalent to today's behavior.

Expected: unit tests can assert selected provider options through the fake configurer.

- [x] **Step 6: Run runtime unit tests**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Expected: assignment and options factory tests pass.

- [ ] **Step 7: Commit**

```powershell
git add app/src/main/java/com/navis/bkacs/asr/runtime app/src/test/java/com/navis/bkacs/asr/runtime
git commit -m "feat: add provider-aware asr session options"
```

## Task 5: Refactor ONNX Session Managers For Fallback

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`
- Create: `app/src/main/java/com/navis/bkacs/asr/runtime/AsrRuntimeDiagnostics.java`
- Create or generalize: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntimeDiagnostics.java`
- Test: `app/src/test/java/com/navis/bkacs/asr/model/OnnxSessionManagerTest.java`
- Test: `app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManagerTest.java`

- [ ] **Step 1: Write failing tests for diagnostics and idempotent fallback**

Test cases:

```java
// initial diagnostics selectedMode is null or CPU_ONLY before load
// CPU load records requested=CPU_ONLY selected=CPU_ONLY
// AUTO load records fallback reason when QNN creation throws before CPU retry
// close() clears all three sessions and leaves diagnostics readable
```

Repeat the same shape for VPCD punctuation model-session creation. Tokenizer sessions should stay CPU-only in this plan.

Expected: tests fail until managers expose diagnostics and fallback control.

- [x] **Step 2: Split session creation per component**

Refactor ASR `load(...)` so encoder, decoder, and joiner can each receive options from `OrtSessionOptionsFactory`.

Expected: CPU-only behavior is unchanged.

- [x] **Step 3: Split VPCD model session creation from tokenizer session creation**

Refactor punctuation load so `model.mobile.onnx` can receive QNN-aware options, while `tokenizer.encode.onnx` and `tokenizer.decode.onnx` continue to use CPU-compatible ORT Extensions options.

Expected: current `PunctuationBundleGoldenOutputTest` remains CPU-stable.

- [x] **Step 4: Implement app-level fallback**

For `AUTO_QNN_HTP_THEN_CPU`:

1. Try the assigned QNN/CPU mix.
2. If any `OrtException`, `UnsatisfiedLinkError`, or `RuntimeException` occurs during QNN setup, close all partially opened sessions.
3. Recreate affected sessions with CPU-only options.
4. Store fallback reason in ASR or punctuation diagnostics.

Expected: no partially initialized QNN session leaks into CPU fallback.

- [x] **Step 5: Implement strict mode**

For `QNN_HTP_STRICT`, do not retry CPU. Let the load fail after closing partial sessions.

Expected: strict device tests can prove whether HTP actually supports the requested graph.

- [x] **Step 6: Keep CPU-only legacy behavior**

`CPU_ONLY` must not call `addQnn`.

Expected: emulator and non-Snapdragon devices keep working even if QNN native libraries are absent.

- [x] **Step 7: Run unit tests**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Expected: existing ASR/punctuation model tests and new fallback tests pass.

- [ ] **Step 8: Commit**

```powershell
git add app/src/main/java/com/navis/bkacs/asr/model/OnnxSessionManager.java app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java app/src/main/java/com/navis/bkacs/asr/runtime app/src/main/java/com/navis/bkacs/postprocess/runtime app/src/test/java/com/navis/bkacs/asr/model app/src/test/java/com/navis/bkacs/postprocess/model
git commit -m "feat: add qnn session fallback for asr and vpcd"
```

## Task 6: Wire Runtime Config Into The ASR And VPCD Pipelines

**Files:**

- Modify: `app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java` if needed.
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/runtime/AssetBackedPunctuationRuntime.java` if that class owns punctuation session creation.
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java` if runtime status is surfaced.
- Modify: `app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java` if runtime status is surfaced.
- Test: `app/src/test/java/com/navis/bkacs/asr/pipeline/AsrEngineFactoryTest.java` or new orchestrator-focused test.
- Test: `app/src/test/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntimeTest.java`

- [ ] **Step 1: Write failing orchestration test**

Cover that `RecognitionSessionConfig.asr.runtime` reaches `OnnxSessionManager.load(...)` and the active punctuation runtime.

Expected: test fails until runtime config is passed through.

- [x] **Step 2: Pass runtime config during session load**

Change call shape from:

```java
sessionManager.load(resolvedPaths, inferenceConfig);
```

to a provider-aware overload:

```java
sessionManager.load(resolvedPaths, inferenceConfig, modelConfig, runtimeConfig);
```

Expected: `StreamingInferenceEngine` continues to receive loaded sessions the same way as before.

- [x] **Step 3: Emit diagnostics**

Log one line after session load:

```text
ASR_RUNTIME requested=<mode> selected=<mode> model=<modelName> encoder=<provider> decoder=<provider> joiner=<provider> fallbackReason=<reason-or-empty>
PUNCT_RUNTIME requested=<mode> selected=<mode> model=<modelName> modelSession=<provider> tokenizer=<provider> fallbackReason=<reason-or-empty>
```

Expected: device validation can prove whether NPU or CPU was selected from logcat.

- [ ] **Step 4: Optionally surface selected runtime in UI state**

Only add UI state if useful for manual device testing. Keep it compact, for example `Runtime: QNN HTP` or `Runtime: CPU fallback`.

Expected: no layout churn, no new model-selection behavior.

- [x] **Step 5: Run unit tests**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
```

Expected: pipeline tests pass.

- [ ] **Step 6: Commit**

```powershell
git add app/src/main/java/com/navis/bkacs/asr/pipeline app/src/main/java/com/navis/bkacs/asr/model app/src/main/java/com/navis/bkacs/postprocess app/src/main/java/com/navis/bkacs/asr/ui app/src/test/java/com/navis/bkacs/asr app/src/test/java/com/navis/bkacs/postprocess
git commit -m "feat: wire qnn runtime mode through asr and vpcd pipelines"
```

## Task 7: Add Instrumentation Coverage For CPU Fallback

**Files:**

- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnRuntimeFallbackInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnRuntimeFallbackInstrumentationTest.java`
- Modify: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationBundleGoldenOutputTest.java`

- [ ] **Step 1: Write fallback instrumentation test**

Create a test that selects:

```text
model = zipformer/qnn_u16u8
runtime = AUTO_QNN_HTP_THEN_CPU
```

On emulator or unsupported mobile hardware, expected selected mode is `CPU_ONLY` with a non-empty fallback reason.

- [ ] **Step 2: Write VPCD fallback instrumentation test**

Create a test that selects:

```text
model = models/punctuation/vpcd/vpcd_balanced
runtime = AUTO_QNN_HTP_THEN_CPU
```

On emulator or unsupported mobile hardware, expected selected mode is `CPU_ONLY` with a non-empty fallback reason, while tokenizer sessions remain CPU.

- [ ] **Step 3: Assert ASR output still matches**

Reuse `speech/sample-1.mp3` and `expected_outputs.jsonl` from the existing Zipformer parity flow.

Expected: fallback path does not return a decode error and produces a non-empty/usable transcript. Exact FP32 transcript parity is not required for `zipformer/qnn_u16u8`.

- [ ] **Step 4: Assert VPCD output still matches**

Reuse `golden_samples.jsonl` from the VPCD bundle.

Expected: fallback path produces the same normalized punctuation output as current CPU runtime.

- [ ] **Step 5: Keep current parity tests CPU-stable**

Do not make `ZipformerBundleParityTest` or `PunctuationBundleGoldenOutputTest` require QNN. They should keep proving that bundle-backed ASR and punctuation work on CPU.

- [ ] **Step 6: Run fallback instrumentation**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest --no-daemon
```

Expected on emulator/non-NPU device: test passes through CPU fallback.

- [ ] **Step 7: Commit**

```powershell
git add app/src/androidTest/java/com/navis/bkacs/asr/runtime app/src/androidTest/java/com/navis/bkacs/asr/bundle app/src/androidTest/java/com/navis/bkacs/postprocess/runtime
git commit -m "test: cover qnn auto fallback to cpu for asr and vpcd"
```

## Task 8: Add Strict HTP Device Validation

**Files:**

- Create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnHtpStrictDeviceTest.java`
- Create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnHtpStrictDeviceTest.java`
- Modify: `docs/qnn-device-validation.md`

- [ ] **Step 1: Add test assumptions for physical Snapdragon device**

Skip unless an instrumentation argument explicitly opts in:

```text
qnn.htp.required=true
```

Expected: CI/emulator does not fail because no NPU is present.

- [ ] **Step 2: Add encoder-only strict validation**

Run `zipformer/qnn_u16u8` with:

```text
executionMode = QNN_HTP_STRICT
componentPolicy = encoder QNN HTP, decoder CPU, joiner CPU
session.disable_cpu_ep_fallback = 1 for QNN session
```

Expected on supported device: session creation succeeds, sample decode completes, diagnostics show encoder QNN HTP.

- [ ] **Step 3: Add VPCD model-session strict validation**

Run the fixed-shape VPCD QDQ candidate with:

```text
executionMode = QNN_HTP_STRICT
componentPolicy = punctuation model QNN HTP, tokenizer CPU
session.disable_cpu_ep_fallback = 1 for QNN model session
```

Expected on supported device: punctuation model session creation succeeds, golden samples complete, diagnostics show VPCD model session QNN HTP and tokenizer CPU.

- [ ] **Step 4: Add full-offload strict validation**

Attempt `encoder + decoder + joiner` QNN HTP under strict mode.

Expected: pass only if all components are supported. If it fails, record the unsupported component/error in `docs/qnn-device-validation.md` and keep production on the encoder-only or CPU path.

- [ ] **Step 5: Capture provider diagnostics**

Save or paste the relevant logcat lines into `docs/qnn-device-validation.md`:

```text
ASR_RUNTIME requested=QNN_HTP_STRICT selected=QNN_HTP ...
PUNCT_RUNTIME requested=QNN_HTP_STRICT selected=QNN_HTP ...
```

Expected: the doc shows whether the physical test proved NPU execution or fell back/failed.

- [ ] **Step 6: Run strict device test**

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.postprocess.runtime.VpcdQnnHtpStrictDeviceTest -Pandroid.testInstrumentationRunnerArguments.qnn.htp.required=true --no-daemon
```

Expected on supported Snapdragon target: strict tests pass for the selected ASR and VPCD component policies.

- [ ] **Step 7: Commit**

```powershell
git add app/src/androidTest/java/com/navis/bkacs/asr/runtime/QnnHtpStrictDeviceTest.java app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnHtpStrictDeviceTest.java docs/qnn-device-validation.md
git commit -m "test: add strict qnn htp validation for asr and vpcd"
```

## Task 9: Benchmark And Decide Promotion

**Files:**

- Optional create: `app/src/androidTest/java/com/navis/bkacs/asr/runtime/ZipformerQnnBenchmarkTest.java`
- Optional create: `app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/VpcdQnnBenchmarkTest.java`
- Modify: `docs/qnn-device-validation.md`
- Modify: `README.md`
- Modify: `modelassets/README.md`

- [ ] **Step 1: Add a small benchmark harness**

Measure at least:

```text
session creation time
first final decode latency
warm final decode latency
peak memory if available
selected runtime diagnostics
VPCD tokenizer CPU time vs model-session time
```

Expected: benchmark can compare `zipformer/fp32 CPU`, `zipformer/qnn_u16u8 CPU`, `zipformer/qnn_u16u8 QNN HTP`, `vpcd CPU`, `vpcd QDQ CPU`, and `vpcd QDQ QNN HTP`.

- [ ] **Step 2: Run repeated samples on physical device**

Run at least 5 warm iterations per mode.

Expected: results are stable enough to decide whether QNN HTP is worth enabling.

- [ ] **Step 3: Write the production decision**

Update `docs/qnn-device-validation.md` with one of:

```text
Decision: keep CPU default; QNN path remains experimental.
Decision: expose AUTO_QNN_HTP_THEN_CPU as opt-in.
Decision: promote AUTO_QNN_HTP_THEN_CPU for zipformer/qnn_u16u8 and/or the fixed-shape VPCD QDQ candidate on supported devices.
```

Expected: no ambiguity about what ships.

- [ ] **Step 4: Update user-facing docs**

Update `README.md` and `modelassets/README.md` so they distinguish:

- packaged quantized bundle
- CPU execution of quantized bundle
- QNN HTP/NPU execution
- CPU fallback when QNN is unavailable
- why VPCD tokenizer graphs remain CPU in the first production slice

- [ ] **Step 5: Run final verification**

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
```

Expected: all relevant tests pass on the selected validation devices.

- [ ] **Step 6: Commit**

```powershell
git add app/src/androidTest/java/com/navis/bkacs/asr/runtime app/src/androidTest/java/com/navis/bkacs/postprocess/runtime docs/qnn-device-validation.md README.md modelassets/README.md
git commit -m "docs: record qnn htp benchmark and fallback decision"
```

## Acceptance Criteria

- `zipformer/qnn_u16u8` still runs on CPU through the existing bundle flow without decode errors and with an accepted non-empty transcript. Exact FP32 transcript parity is not required for this quantized candidate.
- VPCD still runs correctly on CPU through the existing bundle flow.
- The active VPCD QDQ bundle has quantization metadata and explicitly documents that the active namespace is the dynamic CPU-safe baseline.
- The fixed-shape VPCD `qnn_fixed_1024x128` candidate is the only VPCD model-session target for strict QNN HTP validation.
- On a device without usable QNN HTP/NPU, `AUTO_QNN_HTP_THEN_CPU` falls back to CPU and still produces the expected ASR and VPCD outputs.
- On a supported Snapdragon device, strict validation can create at least the targeted QNN HTP session policy for Zipformer and VPCD without silent CPU fallback.
- Zipformer production promotion is based on runnable output, strict QNN HTP proof, and benchmark value, not exact FP32 transcript parity.
- Logs or diagnostics clearly show requested mode, selected mode, component provider assignment, and fallback reason.
- `QNN_HTP_STRICT` fails loudly if QNN cannot cover the requested component policy.
- Android unit tests cover config parsing, provider assignment, and fallback behavior.
- Android instrumentation tests cover CPU fallback and physical-device strict QNN validation.
- Docs clearly state whether production should use CPU default, opt-in QNN, or promoted AUTO mode per model family.

## Risk Register

- Custom ORT QNN AAR may not expose the Java API expected by the app version.
  - Mitigation: compile a tiny Gradle check against `OrtSession.SessionOptions.addQnn(...)` before deeper wiring.
- QNN native libraries may be incomplete or ABI-mismatched.
  - Mitigation: fail fast during session creation, log the missing library, and keep CPU fallback intact.
- HTP may reject part of the Zipformer graph even though the model is quantized.
  - Mitigation: strict mode with CPU fallback disabled and per-component validation.
- Zipformer quantized output may drift slightly from the FP32 reference.
  - Mitigation: accept small quantization drift for runtime validation, keep `zipformer/fp32` as CPU reference, and require benchmark/device evidence before production promotion.
- VPCD namespace selection may accidentally replace the CPU-safe dynamic bundle outside the QNN deploy branch.
  - Mitigation: keep `qnn_fixed_1024x128` in the staged sibling namespace until benchmark and strict HTP evidence justify a promotion.
- VPCD tokenizer-dependent text flow still has dynamic lengths even though the model session is fixed-shape.
  - Mitigation: keep tokenizer graphs on CPU and use the fixed-shape runtime padding contract only for the QNN model session.
- Encoder-only NPU may not beat CPU end to end because decoder/joiner loops dominate.
  - Mitigation: benchmark before promotion.
- VPCD model-session NPU may not beat CPU if tokenizer CPU time dominates.
  - Mitigation: benchmark tokenizer and model-session timings separately.
- FP32 manifest namespace drift can confuse future tooling.
  - Mitigation: normalize manifests before runtime validation.

## Recommended Implementation Order

1. Completed: preflight Zipformer and VPCD bundle correctness and current CPU tests.
2. Completed: stage the Python-verified VPCD fixed-shape candidate for QNN HTP under a separate Android namespace.
3. Completed: add runtime config, provider assignment, diagnostics, strict mode, and AUTO CPU fallback scaffolding.
4. Next: follow `docs/plans/2026-05-10-qnn-runtime-package-device-validation.md`.
5. Package the custom ORT QNN runtime and prove the APK builds.
6. Add emulator/non-NPU fallback instrumentation for both model families.
7. Validate strict QNN HTP on a physical Snapdragon device for both model families.
8. Benchmark and decide whether to promote or keep opt-in per model family.
