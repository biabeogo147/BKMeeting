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

That tuple is now superseded for implementation purposes.

Reason:

- The real artifact inspection performed on 2026-05-21 produced a cleaner and directly usable official lane:
  - `com.microsoft.onnxruntime:onnxruntime-android-qnn:1.24.3`
  - `com.qualcomm.qti:qnn-runtime:2.42.0`

Phase 2 must implement the artifact-backed tuple above rather than keep chasing the older assumption.

## Locked Java API Surface

The first acceptable Java API for the new Android QNN lane is:

- `ai.onnxruntime.OrtSession.SessionOptions.addQnn(Map<String, String>)`

Why this API is locked:

- It exists in the inspected `onnxruntime-android-qnn:1.24.3` artifact.
- It lets BKMeeting keep the existing session-creation structure with a controlled migration.
- No plugin-registration Java surface was discovered during the first artifact inspection, so the migration should not begin with a speculative plugin rewrite.

## Packaging Contract For The New Lane

For the new official lane:

- Do not consume `app/libs/onnxruntime-release.aar`.
- Do not depend on `third_party/onnxruntime-v1.17.1`.
- Do not read from `app/src/main/jniLibs/arm64-v8a/`.
- Do not read from `app/src/main/qnnassets/qnn/hexagon/`.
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

Phase 2 implementation must therefore:

- add a parallel flavor, e.g. `qnnOfficialArm64`
- bind that flavor to `onnxruntime-android-qnn:1.24.3`
- rely on the transitive `qnn-runtime:2.42.0`
- keep `cpuCompat` for emulator and safe baseline work
- leave the frozen legacy custom-ORT/manual-QAIRT lane untouched until Phase 3 deletion

## First Verification Gate

The new lane is only considered valid when all of the following are true:

- local Gradle resolution succeeds with the locked tuple
- unit tests prove the new lane does not depend on the legacy custom AAR or manual staged runtime assets
- instrumentation on the current Snapdragon device creates a strict QNN session through the new lane
- retained QDQ models prove real NPU execution before the repo deletes legacy scope
