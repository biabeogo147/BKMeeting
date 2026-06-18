# BKMeeting Agent Handbook

## Mission

`BKMeeting` owns the Android app runtime for on-device ASR and punctuation.

This repo is the source of truth for:

- Android runtime wiring
- bundle packaging and staging under `modelassets/`
- app-side validation on emulator and physical Snapdragon devices
- runtime diagnostics, smoke flows, and promotion evidence on Android

## Repo Boundary

`python-model-test` is the upstream sibling repo for:

- model export
- quantization
- fixed-shape preparation
- AI Hub compile and deployment packaging
- host-side bundle verification

Do not move model-research logic into `BKMeeting` unless the task explicitly changes repo boundaries.

## Default Working Lanes

- `cpuCompat`
  - default local lane
  - emulator-safe
  - CPU-safe control path
- `qnnOfficialArm64`
  - official Android QNN lane
  - physical Snapdragon validation path
  - not a substitute for emulator-safe local development

## Validation Truth Rules

- Never claim NPU success from emulator-only evidence.
- Treat `python-model-test` as the source of truth for export, quantize, fixed-shape prep, and AI Hub artifact generation.
- Treat `BKMeeting` as the source of truth for Android runtime integration, packaging, smoke flows, and physical-device validation.
- Fresh commands beat stale memory. Validation claims should name the exact task, script, or test that was rerun.
- If a hosted-device result conflicts with emulator behavior, trust the hosted device for QNN/NPU questions and use the emulator for shared app logic and UI-contract questions.

## Docs Maintenance Rules

- Update `docs/README.md` whenever the canonical doc topology changes.
- Update the matching canonical doc when runtime behavior, packaging behavior, or validation flow changes.
- Move completed work from `docs/plans/active/` into `docs/improvement-process/` as a single completed-phase record.
- Leave `docs/plans/archive/` historical.
- Leave `docs/report/**` alone unless the task is explicitly report work.
- Keep canonical docs portable:
  - use repo-relative paths for `BKMeeting` files
  - use placeholders such as `<BKMEETING_ROOT>`, `<PYTHON_MODEL_TEST_ROOT>`, `<ANDROID_SDK_ROOT>`, `<QAIRT_ROOT>`
  - avoid machine-local absolute paths

## Testing Guidance By Task Type

- Docs-only change
  - run `tools/docs/check-docs-integrity.ps1`
  - scan for stale links or machine-local paths
- CPU-safe runtime change
  - keep `cpuCompat` unit tests and emulator smoke green
  - prefer `CpuCompatLaneSmokeTest` for shared app-contract checks
- QNN runtime or packaging change
  - rerun local preflight and QNN packaging verification
  - rebuild `qnnOfficialArm64`
  - do not promote without physical-device evidence
- Instrumentation or hosted-device change
  - record the exact adb or Gradle command
  - distinguish strict-session proof from user-flow smoke proof

## Asset And Model Caveats

- `modelassets/` may contain generated or synchronized bundle content; inspect before editing by hand.
- Precompiled artifacts can be valid Android deployment inputs even when they are not CPU-loadable on host.
- Bundle truth files and golden samples should reflect the currently staged bundle behavior, not assumptions from older lanes.

## Onboarding Read Order

1. `README.md`
2. `AGENTS.md`
3. `docs/README.md`
4. `docs/architecture/overview.md`
5. `docs/architecture/testing.md`
6. `docs/qnn/playbook.md`
7. `docs/qnn/android-qnn-official-migration.md`
