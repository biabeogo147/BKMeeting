# Legacy Custom ORT / Manual QAIRT Scope Freeze

Effective date: 2026-05-21

Migration branch:

- `qnn-android-official-migration`
- branch-point commit: `2d72ff5410d811c2faad4d6e7c11635f476ae731`

Scope freeze rule:

- During Phase 2, the paths below are reference-only.
- They may be read to understand historical behavior, but they must not receive new feature work, new debugging fixes, or new packaging changes.
- The replacement implementation work must land only in the official Android QNN runtime lane.
- Once Phase 2 is proven green on the current Snapdragon device, Phase 3 deletes this scope completely.

Frozen legacy paths:

- `third_party/onnxruntime-v1.17.1/`
- `app/libs/onnxruntime-release.aar`
- `tools/qnn/build-ort-android-qnn.ps1`
- `tools/qnn/package-ort-android-qnn-aar.ps1`
- `tools/qnn/stage-qairt-runtime.ps1`
- `app/src/main/jniLibs/arm64-v8a/`
- `app/src/main/qnnassets/qnn/hexagon/`
- `app/src/main/java/com/navis/bkacs/runtime/QnnHtpRuntimeEnvironment.java`
- the custom-AAR detection and manual QAIRT packaging logic in `app/build.gradle.kts`
- `docs/qnn/playbook.md`
- `docs/qnn/validation-log.md`
- `docs/plans/archive/2026-05-10-qnn-runtime-package-device-validation.md`

Deletion promise:

- No long-term dual path is allowed.
- This frozen scope exists only to support a controlled migration.
- If Phase 2 fails, we debug the new official lane instead of reviving this frozen lane.
