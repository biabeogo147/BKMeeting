# BKMeeting Documentation and Runtime Naming Refactor Plan

**Status:** Active

**Goal:** Replace numbered experiment identities with behavioral runtime names and rebuild BKMeeting documentation into a maintainable learning path for developers and agents.

**Scope:** BKMeeting runtime configuration, source/tests that consume it, developer documentation, evidence consolidation, plan lifecycle, and documentation integrity tooling. Preserve `docs/report/**` byte-for-byte, production behavior, model bytes, provider defaults, runtime packages, UI flow, and the active QDC benchmark plan.

**Counterpart plan:** `quantized-viet-asr-model/docs/plans/active/2026-07-17-bkmeeting-document-link-migration.md`.

## Options Considered

| Approach | Advantages | Trade-offs | Decision |
|---|---|---|---|
| Rename headings while retaining the current documentation tree | Small diff and low immediate effort | Keeps duplicated ownership, historical noise, and brittle navigation | Rejected |
| Generate API documentation from source | Broad symbol coverage | Does not explain system intent, truth boundaries, or learning order | Rejected |
| Rebuild a small canonical guide set and consolidate durable history into evidence | Clear ownership, role-based onboarding, and lower maintenance cost | Requires a deliberate breaking rename and link migration | Selected |

## Selected Approach

Use behavior-based identifiers in the runtime contract with no legacy aliases. Replace the current documentation topology with a flat canonical guide set, a small retained-evidence collection, and the `active` to `completed` plan lifecycle. Raw historical details remain available in Git history; the report module is explicitly excluded from migration.

## Expected Repository Changes

- `app/src/**` and matching tests: behavioral configuration identifiers with unchanged defaults and semantics.
- `docs/*.md`: canonical onboarding, architecture, source tour, configuration, testing, Qualcomm NPU operations, and QDC benchmark guides.
- `docs/evidence/`: five concise retained records with stable metrics and decisions.
- `docs/plans/`: shared template plus active/completed lifecycle; the QDC benchmark plan remains active.
- `tools/docs/`: documentation integrity checks aligned with the new topology.
- `docs/report/**`: no changes; initial Git tree is `c0cce400a5d4321e447c694ac68012cf07c6b160`.

## Canonical Docs To Update

- `README.md` and `AGENTS.md`: point to the new documentation entrypoint and workflow.
- `docs/README.md`: own the learning path and task-to-document routing.
- `docs/runtime-configuration.md`: own the breaking configuration contract.
- `docs/architecture.md` and `docs/source-code-guide.md`: own runtime boundaries and call chains.
- `docs/testing.md`, `docs/qualcomm-npu-operations.md`, and `docs/qdc-appium-benchmark.md`: own verification and device operations.
- `app/src/main/modelassets/README.md`: align the handoff terminology and documentation links.

## Tasks

- [x] Add contract tests, perform the runtime rename, and verify unchanged behavior.
- [x] Build the canonical developer documentation and role-based learning path.
- [x] Consolidate durable historical findings into five evidence records.
- [x] Migrate plan lifecycle and documentation integrity tooling; remove obsolete documentation topology.
- [x] Update the counterpart repository's canonical BKMeeting links.
- [x] Run all repository gates, verify the report tree is unchanged, and close this plan.

Check a task only after its output and verification pass. Record evidence immediately after each task. A blocked plan remains in `active/` with its blocker documented.

## Verification Gates

- `./gradlew :app:testCpuCompatDebugUnitTest` — CPU runtime and configuration contracts pass.
- `./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest` — benchmark/runtime contracts pass.
- `./gradlew :app:verifyQnnRuntimePackageInputs` — Qualcomm runtime package inputs remain valid.
- `./gradlew :app:assembleQnnOfficialArm64Benchmark` — benchmark APK builds successfully.
- `pwsh -File tools/docs/check-docs-integrity.test.ps1` — checker tests pass.
- `pwsh -File tools/docs/check-docs-integrity.ps1` — links, anchors, and canonical topology pass.
- Repository naming, path, secret, generated-artifact, and report-tree audits pass.
- `git diff --check` — no whitespace errors.

## Progress Log

- 2026-07-17: Read-only discovery completed. Selected the modular documentation rebuild after comparing incremental cleanup and generated API documentation. Captured the immutable report tree as `c0cce400a5d4321e447c694ac68012cf07c6b160` and created this plan before any other tracked change.
- 2026-07-17: Added configuration contract tests first and observed the expected compile failure for the missing behavioral fields. Implemented the breaking rename across configuration, loader, decoder, inference, orchestration, tests, base assets, and benchmark labels; removed the unused buffering/allocation toggle. Both CPU and benchmark unit-test suites pass with unchanged execution semantics.
- 2026-07-17: Rebuilt the canonical documentation as a role-based learning path covering onboarding, system context, source call chains, runtime configuration, testing, Qualcomm NPU operations, and the QDC benchmark contract. Documentation integrity scans 23 maintained Markdown files with zero link or heading-anchor findings.
- 2026-07-17: Consolidated durable latency, output-contract, artifact, VPCD, and QNN findings into five checksum/behavior-based evidence records. Replaced the archive topology with the active/completed lifecycle and removed the superseded architecture, Qualcomm, experiment-history, and archived-plan trees after coverage review.
- 2026-07-17: Updated and verified the sibling `quantized-viet-asr-model` documentation links; its full suite passed with `91 passed, 2 skipped` using a workspace pytest basetemp, and no pipeline source changed.
- 2026-07-17: Final BKMeeting verification passed both unit suites, QNN package verification, benchmark APK assembly, documentation tests/integrity, naming/path/secret/generated-output audits, and whitespace checks. The immutable report tree remains `c0cce400a5d4321e447c694ac68012cf07c6b160`.

## Completion

Fill this section only after every task and required gate passes.

**Completion Status:** Completed

**Verification Evidence:**

- `./gradlew :app:testCpuCompatDebugUnitTest :app:testQnnOfficialArm64BenchmarkUnitTest :app:verifyQnnRuntimePackageInputs :app:assembleQnnOfficialArm64Benchmark --no-daemon` — `BUILD SUCCESSFUL`.
- `powershell.exe -File tools/docs/check-docs-integrity.test.ps1` — passed.
- `powershell.exe -File tools/docs/check-docs-integrity.ps1` — 23 maintained Markdown files, zero warnings/failures.
- Naming, machine-path, secret, generated-output, and removed-topology audits — passed on tracked text outside `docs/report/**`.
- `git rev-parse HEAD:docs/report` — unchanged tree `c0cce400a5d4321e447c694ac68012cf07c6b160`.
- `git diff --check` — passed.
- Sibling `pytest --basetemp build/pytest-bkmeeting-doc-link-migration` — `91 passed, 2 skipped`; compileall and cross-repository target audit passed.

**Canonical Docs Updated:**

- `README.md`, `AGENTS.md`, and `docs/README.md` — entrypoint, working agreement, and role-based learning path.
- `docs/getting-started.md`, `docs/architecture.md`, `docs/source-code-guide.md`, and `docs/runtime-configuration.md` — onboarding and runtime contracts.
- `docs/testing.md`, `docs/qualcomm-npu-operations.md`, and `docs/qdc-appium-benchmark.md` — verification and device operations.
- `docs/evidence/**` — five retained behavior/checksum-based records.
- `modelassets/README.md` — Android asset and handoff contract.

**Repository Update Notes:** Numbered experiment identities and the legacy upstream repository name were removed from maintained tracked text outside the immutable report module. Runtime behavior/provider defaults/model bytes/UI flow remain unchanged; the QDC CPU–NPU benchmark plan remains active pending device access.
