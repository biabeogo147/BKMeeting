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

- [x] Replace stale model metrics and checksums with the canonical upstream record.
- [x] Document the exact BKMeeting staging delta and invalidate old performance claims.
- [x] Run documentation, naming, report-tree, and cross-repository evidence audits.
- [x] Close the plan and keep the QDC benchmark plan active.

## Verification Gates

- Cross-repository JSON/Markdown audit — expected: every copied artifact field equals current upstream evidence.
- `powershell.exe -File tools/docs/check-docs-integrity.test.ps1` — checker tests pass.
- `powershell.exe -File tools/docs/check-docs-integrity.ps1` — maintained links and anchors pass.
- `git diff --check` — no whitespace errors.
- `git rev-parse HEAD:docs/report` — immutable report tree remains unchanged.

## Progress Log

- 2026-07-17: Read-only audit found that both staged Android compiled bundles differ from the current upstream artifacts. Selected checksum-keyed cross-repository ownership instead of retaining or duplicating stale model reports. Created this plan before other tracked changes.
- 2026-07-17: Replaced the old artifact record with exact fields from upstream `retained-artifacts.json` and the VLSP100 report. Added the full clean-rebuild artifact IDs, input/package/ONNX checksums, compile/target/hosted job IDs, graph coverage, and current quality metrics.
- 2026-07-17: Recorded the exact staging mismatch: Zipformer production bytes are an older non-quantized FP32 encoder; VPCD uses an older compiled target and checksum. Retired all old Android/model latency, package-size, two-sample winner, and current-model strict-proof claims instead of relabeling them.
- 2026-07-17: Automated cross-repository audit matched every retained artifact field and the selected VLSP metrics; the staged-bundle mismatch audit, 24-file documentation integrity scan, stale-metric scan, whitespace check, and immutable report-tree check passed.

## Completion

Fill this section only after every task and gate passes.

**Completion Status:** Completed

**Verification Evidence:**

- Cross-repository retained-artifact audit — all artifact IDs, checksums, compile/target/hosted job IDs, device/runtime, parity and selected VLSP metrics match upstream.
- BKMeeting staging audit — both old targets/checksum prefixes match the actual staged manifests and are labeled stale.
- `powershell.exe -File tools/docs/check-docs-integrity.test.ps1` — passed.
- `powershell.exe -File tools/docs/check-docs-integrity.ps1` — 24 maintained Markdown files, zero warnings/failures.
- Stale performance metric scan — no retired IDs, latency or package-size values remain outside `docs/report/**`.
- `git diff --check` — passed.
- `git rev-parse HEAD:docs/report` — unchanged tree `c0cce400a5d4321e447c694ac68012cf07c6b160`.

**Canonical Docs Updated:**

- `docs/evidence/**` — current checksum-keyed model truth, staging delta and retired legacy performance.
- `docs/architecture.md` — target component contract versus staged Android bytes.
- `docs/qualcomm-npu-operations.md` — explicit synchronization blocker and current-model promotion gate.
- `modelassets/README.md` — exact staged-versus-canonical status.
- `README.md` and `docs/README.md` — route developers to the current artifact record.

**Repository Update Notes:** No model bytes or runtime defaults changed. Production precompiled namespaces remain stale and must not be used for current-model performance claims. The QDC benchmark plan remains active and must use payloads resolved from the canonical upstream checksums.
