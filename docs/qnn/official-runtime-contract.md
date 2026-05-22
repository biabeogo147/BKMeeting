# Official Android QNN Runtime Contract

Effective date: 2026-05-21

## Purpose

Lock the first official Android QNN runtime lane before any Phase 2 implementation work lands.

This document is the source of truth for:

- artifact coordinates
- the Java API surface the app is allowed to target
- packaging expectations for the new Android NPU lane
- the minimum provider-option contract for the first strict device proof

## Primary Sources

- ONNX Runtime QNN execution-provider docs:
  - <https://github.com/onnxruntime/onnxruntime-qnn/blob/main/docs/execution_providers/QNN-ExecutionProvider.md>
- ONNX Runtime Android build docs:
  - <https://onnxruntime.ai/docs/build/android.html>

## Artifact Inspection Record

The contract below is based on real artifact inspection performed in this repo on 2026-05-21, not only on documentation assumptions.

Inspected artifacts:

- `artifacts/official-runtime-inspection/onnxruntime-android-qnn-1.24.3.aar`
- `artifacts/official-runtime-inspection/onnxruntime-android-qnn-1.24.3.pom`
- `artifacts/official-runtime-inspection/qnn-runtime-2.42.0.aar`
- `artifacts/official-runtime-inspection/qnn-runtime-2.42.0.pom`

Observed facts:

- `com.microsoft.onnxruntime:onnxruntime-android-qnn:1.24.3` is a real Android AAR artifact.
- Its `classes.jar` contains `ai/onnxruntime/OrtSession$SessionOptions.class`.
- That `SessionOptions` class contains `addQnn`.
- The same AAR already bundles:
  - `jni/arm64-v8a/libonnxruntime.so`
  - `jni/arm64-v8a/libonnxruntime4j_jni.so`
- Its POM declares a dependency on:
  - `com.qualcomm.qti:qnn-runtime:2.42.0`
- `com.qualcomm.qti:qnn-runtime:2.42.0` is also an Android AAR and already bundles the native runtime pieces the legacy lane staged manually, including:
  - `libQnnHtp.so`
  - `libQnnHtpPrepare.so`
  - `libQnnSystem.so`
  - `libQnnDsp.so`
  - `libQnnGpu.so`
  - `libQnnHtpV68Skel.so`
  - `libQnnHtpV69Skel.so`
  - `libQnnHtpV73Skel.so`
  - `libQnnHtpV75Skel.so`
  - `libQnnHtpV79Skel.so`
  - `libQnnHtpV81Skel.so`
  - matching `Stub.so` companions

## Locked First Target Contract

The first Phase 2 runtime lane must target this tuple:

- `com.microsoft.onnxruntime:onnxruntime-android-qnn:1.24.3`
- transitive `com.qualcomm.qti:qnn-runtime:2.42.0`

Why this is the locked first target:

- It is official and artifact-backed in the current environment.
- It is closer to the repo's existing Java integration surface than a plugin-registration rewrite.
- It removes the need for the repo to vendor a custom ORT AAR.
- It removes the need for the repo to manually stage QNN `.so` files and Hexagon skels for the new lane.

## Relationship To The Earlier Plan Assumption

The initial migration plan named this provisional target:

- `com.microsoft.onnxruntime:onnxruntime-android:1.24.3`
- `com.qualcomm.qti:onnxruntime-android-qnn`
- `com.qualcomm.qti:qnn-runtime:2.45.0`

That tuple is no longer the only relevant reference point.

Reason:

- The real artifact inspection performed on 2026-05-21 produced a cleaner and directly usable official lane:
  - `com.microsoft.onnxruntime:onnxruntime-android-qnn:1.24.3`
  - `com.qualcomm.qti:qnn-runtime:2.42.0`

## Phase 2.5 Runtime Pin

Phase 2.5 device validation now pins the app-side runtime to:

- `com.microsoft.onnxruntime:onnxruntime-android-qnn:1.24.3`
- `com.qualcomm.qti:qnn-runtime:2.45.0`

Why this supersedes the earlier 2.42.0 implementation pin:

- The Qualcomm-maintained Android QNN docs validate the Maven lane against `qnn-runtime:2.45.0`.
- The Snapdragon 8 Gen 2 rerun removed the earlier `Using newer context binary on old SDK` failure only after the app-side runtime was aligned to the newer lane and the precompiled artifacts were regenerated for the same family/runtime track.
- Phase 2.5 therefore treats `2.45.0` as the minimum supported app-side runtime for the precompiled Android lane, while the earlier `2.42.0` inspection record remains useful as historical artifact evidence.

## Locked Java API Surface

The first acceptable Java API for the new Android QNN lane is:

- `ai.onnxruntime.OrtSession.SessionOptions.addQnn(Map<String, String>)`

Why this API is locked:

- It exists in the inspected `onnxruntime-android-qnn:1.24.3` artifact.
- It lets BKMeeting keep the existing session-creation structure with a controlled migration.
- No plugin-registration Java surface was discovered during the first artifact inspection, so the migration should not begin with a speculative plugin rewrite.

## Packaging Contract For The New Lane

For the new official lane:

- Do not consume a repo-vendored ORT Android AAR.
- Do not depend on a vendored ORT source snapshot for the app lane.
- Do not read from the legacy manually staged JNI runtime directory.
- Do not read from the legacy manually staged Hexagon skel asset directory.
- Let Gradle resolve native runtime contents from the official Maven AARs.
- Restrict the new lane to `arm64-v8a`.

Current repo repositories are sufficient for the first target:

- `mavenCentral()` is already present in `settings.gradle.kts`.

## Minimum Provider Option Contract

The first strict HTP lane should start with the minimum contract below:

- `backend_path=libQnnHtp.so`
- `htp_performance_mode=balanced`
- `profiling_level=off`

Optional force-target fields may still be provided when strict device validation needs them:

- `soc_model`
- `htp_arch`
- `device_id`

The new lane must not:

- prepare absolute filesystem paths for backend libraries
- copy skels out of app assets
- mutate `LD_LIBRARY_PATH` or `ADSP_LIBRARY_PATH` from app-owned runtime glue

## Migration Implications

The migrated app lane now:

- uses the parallel `qnnOfficialArm64` flavor
- pins `onnxruntime-android-qnn:1.24.3`
- pins `qnn-runtime:2.45.0`
- keeps `cpuCompat` for emulator and safe baseline work
- fully removes the legacy custom-ORT/manual-QAIRT lane from live build, runtime, and tooling paths

## First Verification Gate

The new lane is only considered valid when all of the following are true:

- local Gradle resolution succeeds with the locked tuple
- unit tests prove the new lane does not depend on the legacy custom AAR or manual staged runtime assets
- instrumentation on the current Snapdragon device creates a strict QNN session through the new lane
- retained or precompiled device proofs demonstrate real NPU execution before the repo deletes legacy scope

## Retained ASR Strict Gate Decision

Decision date: 2026-05-22

Retained Zipformer ASR is no longer a mandatory strict-QNN gate for Phase 2 exit.

Evidence:

- The retained encoder audit at `artifacts/official-device-validation/20260522-kalama-qnn-official-r245/05-retained-asr-operator-audit.json` shows fixed inputs, but also a large set of non-listed or explicitly unsupported operators for QNN EP strict assumptions:
  - `If=6`
  - `Range=25`
  - `Shape=360`
  - `ConstantOfShape=25`
  - `Reshape=180`
  - `Constant=2101`
- The Qualcomm-maintained ONNX Runtime QNN docs state:
  - QNN EP supports only a subset of ONNX operators
  - loops and `If` are not supported
  - dynamic shapes must be fixed to specific values
- The real strict device log at `artifacts/official-device-validation/20260522-kalama-qnn-official-r245/01-retained-asr-strict-real-logcat.txt` shows QNN EP rejecting attention-region nodes on the current Snapdragon 8 Gen 2 target before ORT falls back to CPU assignment, including nodes such as `MatMul`, `Reshape`, `Transpose`, `Slice`, and `Unsqueeze` inside the retained encoder partition.

Contract consequence:

- Do not keep spending app-runtime effort trying to make retained ASR a Phase 2 strict gate.
- Reclassify retained ASR as:
  - a fallback lane
  - a context-generation source lane
  - a non-strict reference lane
- The replacement Phase 2 success criterion is:
  - precompiled ASR strict pass
- precompiled punctuation strict pass
- real app-flow smoke green on the same Snapdragon target
- retained ASR only needs to remain usable as a reference or fallback source lane

## Sample-Flow Root Cause And Resolution

Resolution date: 2026-05-22

The remaining real-app blocker on the Snapdragon 8 Gen 2 target was not a provider-option issue.

Root cause:

- `runSample()` fed prerecorded audio through the same partial-emission loop used for live audio.
- Because the prerecorded sample is consumed much faster than wall-clock playback, the orchestrator repeatedly re-ran partial decode work for the same segment while the sample was still being drained.
- This inflated the sample path until the UI could sit in `RUNNING` for minutes even though strict model bring-up was already green.

Resolution:

- Keep live partial emission behavior for the microphone path.
- Run prerecorded sample assets through an offline sample mode that does not spam partial decodes during the drain loop.
- Preserve the strict precompiled model/runtime contract; no provider-option tuning was required for this unblock.

Evidence:

- no-postprocess sample-path regression fixed:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun11-no-postprocess-sample-mode/01-no-postprocess-instrumentation.txt`
- real app-flow smoke green after the sample-path fix:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun13-ui-smoke-awake/01-ui-smoke-instrumentation.txt`
- strict precompiled regression rerun still green:
  - `artifacts/official-device-validation/20260522-kalama-qnn-official-r245-rerun14-precompiled-strict-regression/01-precompiled-strict-instrumentation.txt`
