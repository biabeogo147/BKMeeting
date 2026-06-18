# Plans

This folder keeps dated implementation plans.

- `active/`
  - live work that has not yet been folded into a completed phase record
- `archive/`
  - historical plans kept for context after the work moved on

Important:

- archived plans preserve the language, filenames, and assumptions that were true when they were written
- they may reference older doc names that have since been consolidated into `docs/architecture/` or `docs/qnn/`
- use `docs/architecture/` and `docs/qnn/` for the canonical current state
- use `docs/improvement-process/` for completed-phase direction, outcomes, and evidence
- use archive plans only when you need implementation history
- `active/` should stay intentionally small and may contain only `README.md` when no live plan exists
- once a phase is completed, its direction and results should be consolidated into a single file under `docs/improvement-process/`

## Writing rules for new active plans

- Put only genuinely live work in `active/`.
- Every plan should say:
  - what problem it is solving
  - what repo surfaces are expected to change
  - how success will be verified
  - which canonical docs must be updated if the work lands
- Prefer one plan per coherent effort instead of reopening old archived plans.
- If a task only preserves history or evidence, it probably belongs in `docs/improvement-process/`, not `active/`.

## Closure rules before archiving

- Do not move a plan to `archive/` until current-state docs and evidence docs have been updated.
- A completed plan should leave behind:
  - updated canonical docs for the live repo behavior
  - updated `docs/improvement-process/` files for completed direction and outcomes
  - a short closure note inside the plan itself
- The closure note should include at minimum:
  - `Completion Status`
  - `Canonical Docs Updated`
  - `Repository Update Notes`
- `Repository Update Notes` should name the repo docs, scripts, tests, configs, or runtime lanes that became the maintained source of truth.
