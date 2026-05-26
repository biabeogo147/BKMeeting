# Improvement Process

This folder is the execution-history surface for the Android realtime and QNN optimization work.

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
