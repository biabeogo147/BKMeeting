# Current Model Evidence Alignment Plan

**Status:** Active

**Goal:** Align BKMeeting model claims with the current checksum-keyed artifacts and VLSP100 evidence owned by `quantized-viet-asr-model`.

**Scope:** BKMeeting canonical architecture, Qualcomm operations, model evidence index/records, modelassets guidance, and documentation integrity. Do not change model bytes, catalogs, provider defaults, production UI, QDC benchmark source, or `docs/report/**`.

## Options Considered

| Approach | Advantages | Trade-offs | Decision |
|---|---|---|---|
| Keep historical numbers and add a small warning | Minimal diff | Readers can still mistake stale two-sample and old artifact metrics for the current model | Rejected |
| Copy the complete upstream VLSP100 report into BKMeeting | All numbers are local | Duplicates model ownership and will drift after the next rebuild | Rejected |
| Reference upstream evidence and keep only an exact Android staging-delta table | One model source of truth; makes stale bundles impossible to mistake for current artifacts | Android docs must explicitly show a temporary sync blocker | Selected |

## Selected Approach

Treat `quantized-viet-asr-model/docs/evidence/retained-artifacts.json` and its VLSP100 report as model truth. Replace old model/checksum claims with the current artifact IDs, compile/target/job IDs, checksums, graph coverage, and quality metrics. Mark the currently staged BKMeeting bundles as legacy bytes by exact comparison, and remove performance claims that were measured on those bytes. Keep Android runtime/package evidence only when it is representation-independent or clearly labeled historical.

## Expected Repository Changes

- `docs/evidence/`: current upstream model record, explicit staging mismatch, and retirement of stale performance numbers.
- `docs/architecture.md`, `docs/qualcomm-npu-operations.md`, `modelassets/README.md`: distinguish desired canonical artifact from currently staged Android bytes.
- `docs/README.md`: route model metrics to upstream truth and Android metrics to device evidence.

## Canonical Docs To Update

- `docs/architecture.md`: artifact and truth boundaries.
- `docs/qualcomm-npu-operations.md`: sync gate before strict/device testing.
- `modelassets/README.md`: current staging status.
- `docs/evidence/README.md`: evidence ownership and validity.

## Tasks

- [ ] Replace stale model metrics and checksums with the canonical upstream record.
- [ ] Document the exact BKMeeting staging delta and invalidate old performance claims.
- [ ] Run documentation, naming, report-tree, and cross-repository evidence audits.
- [ ] Close the plan and keep the QDC benchmark plan active.

## Verification Gates

- Cross-repository JSON/Markdown audit — expected: every copied artifact field equals current upstream evidence.
- `powershell.exe -File tools/docs/check-docs-integrity.test.ps1` — checker tests pass.
- `powershell.exe -File tools/docs/check-docs-integrity.ps1` — maintained links and anchors pass.
- `git diff --check` — no whitespace errors.
- `git rev-parse HEAD:docs/report` — immutable report tree remains unchanged.

## Progress Log

- 2026-07-17: Read-only audit found that both staged Android compiled bundles differ from the current upstream artifacts. Selected checksum-keyed cross-repository ownership instead of retaining or duplicating stale model reports. Created this plan before other tracked changes.

## Completion

Fill this section only after every task and gate passes.

**Completion Status:** Active

**Verification Evidence:** Pending.

**Canonical Docs Updated:** Pending.

**Repository Update Notes:** Pending.
