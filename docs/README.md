# BKMeeting Docs

This folder is the single index for the maintained `BKMeeting` documentation surface.

Use it to move through four doc lanes in order:

- canonical current-state docs
- evidence and optimization history
- live implementation plans
- historical archives

`docs/report/**` is intentionally a separate report-source subtree.
It exists in this repo, but it is not part of the canonical runtime-doc reading lane for day-to-day development.

If you are new to the repo, read the docs in this order:

1. `docs/architecture/overview.md`
2. `docs/architecture/runtime-config.md`
3. `docs/architecture/testing.md`
4. `docs/qnn/android-qnn-official-migration.md`
5. `docs/qnn/qualcomm-official-pipeline-options.md`
6. `docs/qnn/playbook.md`
7. `docs/qnn/validation-log.md`
8. `docs/qnn/qdc-appium-model-benchmark.md`
9. `docs/improvement-process/README.md`
10. `docs/plans/README.md`
11. `docs/plans/active/`

## Canonical doc map

### Architecture

- `docs/architecture/overview.md`
  - current Android runtime architecture, bundle flow, and provider policy
- `docs/architecture/runtime-config.md`
  - config surface, defaults, and runtime execution modes
- `docs/architecture/testing.md`
  - unit, instrumentation, and device-validation entry points

### QNN

- `docs/qnn/android-qnn-official-migration.md`
  - canonical migration, runtime contract, and execution history for the live official Android QNN lane
- `docs/qnn/qualcomm-official-pipeline-options.md`
  - comparison of the most viable Qualcomm-official Android NPU deployment lanes, with step-by-step guidance and source links
- `docs/qnn/playbook.md`
  - the maintained end-to-end runbook from Python bundle prep to Snapdragon validation
- `docs/qnn/validation-log.md`
  - dated validation results, blockers, and the current next step
- `docs/qnn/qdc-appium-model-benchmark.md`
  - minimal benchmark APK, Appium package contract, same-device CPU/NPU protocol, and QDC evidence collection

### Plans

- `docs/plans/README.md`
  - explains the difference between active and archived plans, and how they relate to improvement-process evidence
- `docs/plans/active/`
  - plans that are still being executed and have not yet been folded into a completed phase record; when no live plan exists this folder may contain only its local `README.md`
- `docs/plans/archive/`
  - completed or historical plans kept for context

### Improvement Process

- `docs/improvement-process/README.md`
  - index for phase-by-phase direction, outcomes, and report-ready evidence
- `docs/improvement-process/`
  - the single-file history for completed optimization phases, including both approach and results

### Report Sources

- `docs/report/`
  - report-writing sources that stay separate from the canonical runtime-doc lane in this pass

## Ground rules

- Canonical docs should explain the current state only.
- Improvement-process docs should preserve evidence and completed-phase decisions.
- Live work belongs in `docs/plans/active/`.
- Active plans should say which canonical docs must be updated before the plan can be considered complete.
- Historical detail belongs in `docs/plans/archive/`.
- Current-state docs should avoid date-based filenames.
- Canonical docs should use repo-relative paths and placeholders such as `<QNN_SDK_ROOT>` or `<QDC_SESSION_REMOTE_HOST>`, never machine-specific absolute paths.
- If two docs say the same thing, keep one as canonical and archive or delete the duplicate.
- Archived plans may mention superseded filenames because they record historical execution context rather than the current canonical map.
- `docs/report/**` is allowed to evolve on its own track and is not normalized by this docs pass.
