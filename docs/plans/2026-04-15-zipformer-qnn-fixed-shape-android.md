# BKMeeting Zipformer QNN Fixed-Shape Android Fix Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans or superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix Android runtime support for the bundle-backed `zipformer/qnn_u16u8` model by honoring fixed-shape encoder metadata from `bundle_manifest.json`, while keeping the existing Python-exported bundle contract unchanged.

**Architecture:** Keep the Python bundle as the source of truth. Treat `bundle_manifest.json` as runtime metadata, thread the parsed manifest from `ModelPathResolver.ResolvedModelPaths` into the ASR encoder input preparation path, pad encoder features to the manifest-declared fixed shape, and continue to pass the real frame count through `x_lens`. Add regression coverage so Android catches this class of mismatch before runtime.

**Tech Stack:** Android Java, ONNX Runtime Android, shared `modelbundle` manifest parsing, Android unit tests, Android instrumentation tests, Python bundle parity reference

---

## Confirmed Facts

- The Python-exported `zipformer/qnn_u16u8` bundle runs successfully outside Android when invoked through `test_acoustic_model_onnx` using the bundle manifest.
- The staged Android bundle manifest declares a fixed encoder input shape:
  - `metadata.fixed_encoder_frames = 2009`
  - `metadata.fixed_input_shapes.encoder.x = [1, 2009, 80]`
- Android currently builds encoder input tensors directly from the actual feature frame count in `BeamSearchTransducerDecoder.encodeFeatures(...)`.
- The observed Android runtime failure matches that mismatch exactly:
  - actual frames around `1259`
  - encoder expects `2009`
- Therefore, the first fix target is the Android consumer, not bundle export.

## Scope Lock

- In scope:
  - parse and consume fixed-shape encoder metadata already present in `ResolvedModelPaths.bundleManifest`
  - add a small Android helper for manifest-driven encoder input preparation
  - wire `zipformer/qnn_u16u8` runtime to use padded encoder features with real `x_lens`
  - add unit and instrumentation regression coverage
  - verify both `fp32` and `qnn_u16u8` bundle-backed paths still behave correctly
- Out of scope:
  - re-exporting the bundle
  - changing Python bundle schema
  - adding Android QNN Execution Provider integration
  - changing the default ASR model selection

## Planned File Map

### Runtime

- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Create or modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/decoder/...` helper for encoder input preparation if the logic becomes non-trivial
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java` only if decoder construction must receive manifest-derived settings
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/storage/ModelPathResolver.java` only if a more explicit fixed-shape accessor improves clarity

### Tests

- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
- Create if needed: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/decoder/ZipformerEncoderInputPreparerTest.java`
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`

### Docs

- Modify after verification: `bkmeeting/docs/asr-postprocess-design.md`
- Modify after verification: `bkmeeting/modelassets/README.md`

## Success Gates

Do not call this fix complete until all of these are true:

- `zipformer/qnn_u16u8` encoder input on Android is padded to the manifest-declared fixed shape before ONNX inference
- `x_lens` still carries the real, unpadded frame count
- `zipformer/fp32` behavior remains unchanged
- A unit test covers the fixed-shape padding contract
- Android instrumentation covers at least one `qnn_u16u8` bundle-backed decode path
- `:app:testDebugUnitTest` passes
- `:app:connectedDebugAndroidTest` passes for the ASR bundle coverage

## Task 1: Add A Failing Regression Test For Fixed-Shape Encoder Inputs

**Files:**
- Modify: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoderTest.java`
- Create if needed: `bkmeeting/app/src/test/java/com/navis/bkacs/asr/decoder/ZipformerEncoderInputPreparerTest.java`

- [x] **Step 1: Add a failing unit test that models the manifest contract**

Cover at least:
- input features shorter than `fixed_encoder_frames`
- padded tensor shape becomes `[1, fixed_encoder_frames, feature_dim]`
- original feature values are preserved at the front
- padded tail is zero-filled
- returned effective frame length stays equal to the real input frame count

- [x] **Step 2: Run the ASR decoder unit tests and verify failure**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.asr.decoder.*" --no-daemon
```

Expected: FAIL before implementation because Android does not yet prepare fixed-shape encoder inputs.

## Task 2: Implement Manifest-Driven Encoder Input Preparation

**Files:**
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/decoder/BeamSearchTransducerDecoder.java`
- Create or modify: helper under `bkmeeting/app/src/main/java/com/navis/bkacs/asr/decoder/`
- Modify: `bkmeeting/app/src/main/java/com/navis/bkacs/asr/model/StreamingInferenceEngine.java` only if constructor wiring must change

- [x] **Step 1: Add a small helper that resolves fixed encoder frames from the bundle manifest**

Rules:
- prefer `metadata.fixed_encoder_frames`
- optionally fall back to `metadata.fixed_input_shapes.encoder.x[1]` if present
- treat missing metadata as "dynamic shape" and preserve current behavior

- [x] **Step 2: Pad encoder features only when the bundle declares a fixed shape**

Rules:
- keep feature dimension validation strict
- output tensor shape must be `[1, fixedFrames, numBins]`
- copy real frames to the front
- fill the remainder with zeros
- reject inputs longer than the fixed shape with a clear error instead of silently truncating

- [x] **Step 3: Keep `x_lens` equal to the real number of frames**

This must match Python bundle behavior and preserve valid streaming semantics.

- [x] **Step 4: Re-run the unit tests**

Run:

```bash
./gradlew :app:testDebugUnitTest --tests "com.navis.bkacs.asr.decoder.*" --no-daemon
```

Expected: PASS.

## Task 3: Add Android Regression Coverage For `zipformer/qnn_u16u8`

**Files:**
- Modify: `bkmeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`

- [x] **Step 1: Extend instrumentation coverage so it can run against `zipformer/qnn_u16u8`**

Coverage target:
- instantiate bundle-backed `AsrConfig.ModelConfig` for `models/asr/zipformer/qnn_u16u8`
- run at least one known audio sample through the real app runtime
- assert decode completes without encoder dimension errors
- compare final text against the expected output fixture if the quantized bundle stays text-parity stable enough

- [x] **Step 2: Run the targeted Android test before the fix if practical**

Run:

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest --no-daemon
```

Expected: either FAIL before the runtime fix or PASS after the fix depending on implementation order and emulator availability.
Executed after implementation in this run because the helper-based fix landed immediately after the failing unit-test checkpoint.

- [x] **Step 3: Re-run after implementation and verify pass**

Run:

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.navis.bkacs.asr.bundle.ZipformerBundleParityTest --no-daemon
```

Expected: PASS.

## Task 4: Final Verification And Documentation

**Files:**
- Modify if needed: `bkmeeting/docs/asr-postprocess-design.md`
- Modify if needed: `bkmeeting/modelassets/README.md`

- [x] **Step 1: Re-run the full ASR verification sweep**

Run:

```bash
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:connectedDebugAndroidTest --no-daemon
```

Expected: PASS.

- [x] **Step 2: Update docs only after the runtime fix is verified**

Document:
- `zipformer/qnn_u16u8` requires fixed-shape encoder input preparation on Android
- the manifest is the source of truth for shape-sensitive runtime metadata
- future fixed-shape ASR bundles should reuse the same path

## Notes For The Implementer

- Keep the fix small and manifest-driven; do not create a second hardcoded shape table in Android.
- Avoid burying JSON-shape parsing directly inside ONNX session code if a tiny helper can keep it testable.
- Do not silently truncate feature frames to match fixed shape. If input exceeds the bundle contract, fail loudly.
- If the targeted Android parity test proves too brittle on final text for the quantized model, keep the strongest stable assertion:
  - successful decode completion
  - no invalid-dimension ORT error
  - optionally compare token IDs or normalized text only if stable
