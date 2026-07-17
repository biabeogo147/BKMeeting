# BKMeeting Agent Handbook

## Mission

`BKMeeting` owns the Android app runtime for on-device ASR and punctuation.

This repo is the source of truth for:

- Android runtime wiring
- bundle packaging and staging under `modelassets/`
- app-side validation on emulator and physical Snapdragon devices
- runtime diagnostics, smoke flows, and promotion evidence on Android

## Repo Boundary

`quantized-viet-asr-model` is the upstream sibling repo for:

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
- Treat `quantized-viet-asr-model` as the source of truth for export, quantize, fixed-shape prep, and AI Hub artifact generation.
- Treat `BKMeeting` as the source of truth for Android runtime integration, packaging, smoke flows, and physical-device validation.
- Fresh commands beat stale memory. Validation claims should name the exact task, script, or test that was rerun.
- If a hosted-device result conflicts with emulator behavior, trust the hosted device for QNN/NPU questions and use the emulator for shared app logic and UI-contract questions.

## Docs Maintenance Rules

- Update `docs/README.md` whenever the canonical doc topology changes.
- Update the matching canonical doc when runtime behavior, packaging behavior, or validation flow changes.
- If a task follows a dated plan, treat doc updates as part of the implementation, not optional cleanup at the end.
- Move completed work from `docs/plans/active/` into `docs/improvement-process/` as a single completed-phase record.
- Archive a completed active plan only after its direction and outcomes have been folded into the right maintained docs.
- Leave `docs/plans/archive/` historical.
- Leave `docs/report/**` alone unless the task is explicitly report work.
- Keep canonical docs portable:
  - use repo-relative paths for `BKMeeting` files
  - use placeholders such as `<BKMEETING_ROOT>`, `<QUANTIZED_MODEL_ROOT>`, `<ANDROID_SDK_ROOT>`, `<QAIRT_ROOT>`
  - avoid machine-local absolute paths

## Plan Writing And Closure Rules

- Use `docs/plans/active/` only for work that is genuinely still live.
- Write plans so each phase or task names:
  - the goal
  - the files or surfaces expected to change
  - the verification command or proof that will close the step
  - the docs that must be updated if the step lands
- When a plan changes the current repo behavior, update the canonical current-state doc in the same task.
- When a plan records completed experimental or optimization work, update the matching file under `docs/improvement-process/`.
- Before archiving a completed plan, add a short markdown closure section such as:
  - `Completion Status`
  - `Canonical Docs Updated`
  - `Repository Update Notes`
- `Repository Update Notes` should tell future readers which repo files, docs, scripts, tests, or lanes became the new source of truth.
- If no active work remains, `docs/plans/active/` may contain only its local `README.md`.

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
