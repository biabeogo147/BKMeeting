# Improvement Process

This folder is the maintained evidence surface for the Android realtime and QNN optimization work.

Each completed phase file in this folder should stand on its own and include:

- why the phase existed
- the direction and promotion rules chosen for that phase
- what was implemented or measured
- the resulting winner, fallback, and next step

Use it for:

- phase-by-phase direction and execution records
- phase-by-phase outcome reports
- before/after metric comparisons
- evidence that supports the final report

Recommended reading order for the current optimization story:

1. `phase-stack-comparison-2026-05-24.md`
2. `phase7-2026-05-24-quantization-and-artifact-refresh.md`
3. `phase8-2026-05-25-vpcd-realtime-acceleration.md`

Notes:

- `docs/plans/active/` should only hold plans that are still live and not yet folded into a completed phase record here.
- completed phase plans should move to `docs/plans/archive/`.
- `docs/qnn/` should stay focused on canonical runtime, playbook, and validation docs rather than phase-by-phase execution evidence.

## Evidence Conventions

- Link directly to repo-owned artifacts when the artifact is part of the evidence claim and the path is stable under `BKMeeting/`.
- Summarize key metrics inline when a reader should understand the conclusion without opening raw logs first.
- Cross-repo references to `python-model-test` are acceptable when they are the real upstream source of the artifact, script, or report being discussed.
- When referencing sibling-repo material, prefer stable relative paths such as `../../../python-model-test/...` or explicit document names, not machine-local absolute paths.
- If a large generated artifact is outside `BKMeeting`, describe why it matters in prose before linking to it.
