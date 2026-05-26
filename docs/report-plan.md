# BKMeeting Final Report Writing Plan

## Goal

Produce one comprehensive technical report that explains the full project from baseline to final state:

- what problem the project solved
- how the Android app, ASR model, punctuation model, and QNN/NPU pipeline fit together
- how the system was improved phase by phase
- how local quantization and Qualcomm AI Hub compile were done in practice
- why the final Qualcomm-aligned deployment lane was chosen
- what trade-offs were accepted between accuracy, latency, and engineering complexity

## Report Output Shape

The final report should be written as one main narrative with appendices.

Recommended shape:

1. `Executive Summary`
2. `Project Scope And Success Criteria`
3. `System Architecture And Repo Split`
4. `Project Journey From Zero To Working Android + NPU`
5. `Realtime Improvement Process On Android`
6. `Model Quantization Pipeline In Python`
7. `Qualcomm AI Hub Compile, Profile, And Deployment Pipeline`
8. `Official Qualcomm Android NPU Options And Why This Project Chose One`
9. `Android Integration And Snapdragon 8 Gen 2 Bring-Up`
10. `Final Results, Trade-Offs, And Current Winner Lanes`
11. `Future Work`
12. `Appendices`

## Source-Of-Truth Repos

The report must explicitly treat the project as a two-repo system:

- `BKMeeting`
  - Android app, runtime contract, build flavors, testing, device validation, improvement phases
- `python-model-test`
  - model export, bundle contract, calibration, quantization, AI Hub compile evidence, Android handoff

## Reading Strategy

When writing each section, read sources in this order:

1. `canonical current-state docs`
2. `phase / improvement docs`
3. `historical plan docs only when canonical docs are too thin`

This matters because some older docs still mention retired file names or superseded lanes.

## Important Documentation Gap

Old `python-model-test` docs still reference:

- `docs/workflows/quantize-qnn-candidates.md`

That file no longer exists.

For report writing, replace it with:

- `python-model-test/src/quantize/README.md`
- `python-model-test/docs/qnn/model-quantization.md`
- `python-model-test/docs/qnn/aihub-retained-lanes.md`
- `python-model-test/docs/workflows/export-verify-smoke.md`
- `python-model-test/docs/workflows/aihub-overview.md`
- `python-model-test/docs/workflows/aihub-rerun.md`
- `python-model-test/docs/workflows/aihub-deployment.md`

---

## Section-By-Section Report Blueprint

### 1. Executive Summary

**Purpose**

State the final outcome in one fast section:

- app now runs with a stable CPU-safe lane and an official QNN lane
- realtime partial UX was recovered
- QNN / NPU deployment was proven on the official Android lane
- final winner lanes were selected for Zipformer and VPCD

**What this section must answer**

- What was the original problem?
- What is the final deployment architecture?
- What were the most important wins?
- What is the current best lane for Android NPU deployment?

**Read these docs first**

- `[BKMeeting] docs/README.md`
- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/qnn/validation-log.md`
- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`
- `[python-model-test] docs/qnn/aihub-retained-lanes.md`

**Use this section to extract**

- final winner lanes
- official lane names
- final proof status
- one-paragraph project conclusion

### 2. Project Scope And Success Criteria

**Purpose**

Explain what this project was actually trying to achieve, and what “done” meant.

The report should define success across four axes:

- `functional`
  - app launches and model assets load
- `UX`
  - partial transcript appears before final punctuation
- `performance`
  - output becomes fast enough to feel closer to realtime
- `deployment`
  - official Android QNN lane runs on Snapdragon 8 Gen 2 class hardware

**What this section must answer**

- Why is this project more than “just run a model on Android”?
- Why are ASR and punctuation separate optimization targets?
- Why were emulator and Snapdragon both needed?

**Read these docs first**

- `[BKMeeting] docs/architecture/overview.md`
- `[BKMeeting] docs/architecture/runtime-config.md`
- `[BKMeeting] docs/architecture/testing.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[BKMeeting] docs/plans/active/2026-05-23-android-realtime-performance-roadmap.md`
- `[python-model-test] docs/architecture/overview.md`

**Supplement if needed**

- `[BKMeeting] docs/plans/archive/2026-05-22-qnn-docs-consolidation-and-realtime-ui-plan.md`

### 3. System Architecture And Repo Split

**Purpose**

Explain the stable architecture before telling the story of optimization.

This section should make the reader understand:

- why there are two repos
- what the shared bundle contract is
- where model logic ends and Android runtime logic begins
- how ONNX Runtime, QNN runtime, and bundle manifests fit together

**What this section must answer**

- Which repo owns model preparation?
- Which repo owns Android execution?
- What does a bundle contain?
- Why is the handoff step mandatory?

**Read these docs first**

- `[BKMeeting] docs/architecture/overview.md`
- `[BKMeeting] docs/architecture/runtime-config.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[python-model-test] docs/architecture/overview.md`
- `[python-model-test] docs/architecture/bundle-contract.md`
- `[python-model-test] docs/workflows/android-handoff.md`
- `[python-model-test] src/model_bundle/README.md`

**Optional code-level support if docs are not enough**

- `python-model-test/src/model_bundle/manifest.py`
- `BKMeeting/app/src/main/java/com/navis/bkacs/modelbundle/`

### 4. Project Journey From Zero To Working Android + NPU

**Purpose**

Tell the story from the beginning, not just the final state.

This section should read like a technical chronology:

1. emulator and baseline Android recovery
2. model load failure diagnosis
3. freeze legacy custom ORT / QAIRT lane
4. move to official Android QNN lane
5. phase-by-phase realtime optimization
6. quantization and compile decisions
7. cloud Snapdragon validation

**What this section must answer**

- What was broken at the start?
- In what order were blockers removed?
- Which decisions unlocked the next step?

**Read these docs first**

- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/improvement-process/README.md`
- `[BKMeeting] docs/improvement-process/phase1-2026-05-23-valid-output-length.md`
- `[BKMeeting] docs/improvement-process/phase2-2026-05-23-incremental-partial-decode.md`
- `[BKMeeting] docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md`
- `[BKMeeting] docs/improvement-process/phase4-2026-05-23-pipeline-decoupling-and-partial-coalescing.md`
- `[BKMeeting] docs/improvement-process/phase5-2026-05-23-dsp-buffering-and-allocation-cleanup.md`
- `[BKMeeting] docs/improvement-process/phase6-2026-05-24-final-path-and-punctuation-promotion.md`
- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`
- `[BKMeeting] docs/improvement-process/phase-stack-comparison-2026-05-24.md`

**Historical supplements for timeline stitching**

- `[BKMeeting] docs/plans/archive/2026-05-21-android-qnn-official-migration.md`
- `[BKMeeting] docs/plans/archive/2026-05-22-qnn-official-phase-2_5-unblock.md`
- `[BKMeeting] docs/plans/archive/2026-05-20-aihub-precompiled-onnx-android-integration-results.md`

### 5. Realtime Improvement Process On Android

**Purpose**

Explain how the app was made progressively better for realtime behavior before model quantization became the dominant lever.

This section should show the logic of the optimization ladder:

- first get valid output
- then incremental partial decode
- then first-partial policy
- then pipeline decoupling
- then DSP / buffer cleanup
- then raw-final and punctuation-promotion split

**What this section must answer**

- Why were Phases 1 to 6 needed before Phase 7 and 8?
- Which changes were algorithmic vs runtime vs UI-contract changes?
- Which phase improved UX most?
- Which phase exposed the punctuation bottleneck clearly?

**Read these docs first**

- `[BKMeeting] docs/improvement-process/phase1-2026-05-23-valid-output-length.md`
- `[BKMeeting] docs/improvement-process/phase2-2026-05-23-incremental-partial-decode.md`
- `[BKMeeting] docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md`
- `[BKMeeting] docs/improvement-process/phase4-2026-05-23-pipeline-decoupling-and-partial-coalescing.md`
- `[BKMeeting] docs/improvement-process/phase5-2026-05-23-dsp-buffering-and-allocation-cleanup.md`
- `[BKMeeting] docs/improvement-process/phase6-2026-05-24-final-path-and-punctuation-promotion.md`
- `[BKMeeting] docs/improvement-process/phase-stack-comparison-2026-05-24.md`
- `[BKMeeting] docs/architecture/testing.md`

**Best output for this section**

- one mini-subsection per phase
- a comparison table of major metrics
- one concluding paragraph explaining why VPCD became the next bottleneck

### 6. Model Quantization Pipeline In Python

**Purpose**

This is the most important technical chapter of the report.

It must explain in detail how the local Python pipeline works for both models:

- data preparation
- calibration preparation
- local quantization
- candidate bundle creation
- local verification
- golden gating
- compile readiness

It must also explain that the two model families did not use the same quantization strategy:

- `Zipformer`
  - local QNN-oriented PTQ/QDQ bundle generation
- `VPCD`
  - local AIMET service-backed quantization with fixed-shape and policy-controlled experiments

**What this section must answer**

- Why did each model need a different quantization path?
- What inputs were needed before quantization started?
- How was calibration data prepared?
- How were candidate lanes compared locally before AI Hub?
- What exactly was considered a pass vs fail?

**Read these docs first**

- `[python-model-test] README.md`
- `[python-model-test] docs/README.md`
- `[python-model-test] docs/architecture/overview.md`
- `[python-model-test] docs/architecture/bundle-contract.md`
- `[python-model-test] docs/workflows/export-verify-smoke.md`
- `[python-model-test] docs/qnn/preflight.md`
- `[python-model-test] docs/qnn/model-quantization.md`
- `[python-model-test] docs/qnn/aihub-retained-lanes.md`
- `[python-model-test] src/quantize/README.md`
- `[python-model-test] src/model_bundle/README.md`
- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`

**Read these historical docs for deeper quantization detail**

- `[python-model-test] docs/plans/archive/2026-03-26-quantize-vpcd.md`
- `[python-model-test] docs/plans/archive/2026-03-28-vpcd-sd8g2-quantize-module.md`
- `[python-model-test] docs/plans/archive/2026-04-15-vlsp-zipformer-balanced-calibration-plan.md`
- `[python-model-test] docs/plans/archive/2026-05-18-vpcd-local-qdq-aihub-compile-plan.md`
- `[python-model-test] docs/plans/archive/2026-05-18-vpcd-aimet-local-quantize-aihub-compile-plan.md`
- `[python-model-test] docs/plans/archive/2026-05-19-vpcd-aimet-quantize-cli-plan.md`
- `[python-model-test] docs/plans/archive/2026-05-20-zipformer-aihub-prep-into-quantize-plan.md`

**Optional code / notebook support for this chapter**

- `python-model-test/On_device_Ai_option1_pilots.ipynb`
- `python-model-test/src/quantize/projects/zipformer.py`
- `python-model-test/src/quantize/projects/vpcd.py`
- `python-model-test/src/quantize/calibration.py`
- `python-model-test/src/aihub/phase7.py`
- `python-model-test/src/aihub/phase8_vpcd.py`

**Required substructure inside the report**

1. `Common local pipeline`
   - export
   - verify
   - smoke
   - bundle contract
2. `Zipformer local quantization`
   - reference bundle
   - calibration inputs
   - quantized bundle
   - candidate verification
3. `VPCD local quantization`
   - source ONNX
   - fixed-shape preparation
   - AIMET service
   - calibration text
   - policy modes
   - golden evaluation
4. `Lane selection logic`
   - why some lanes were rejected locally before AI Hub

### 7. Qualcomm AI Hub Compile, Profile, And Deployment Pipeline

**Purpose**

Explain how the project moved from a locally verified candidate to a Qualcomm-compiled deployment artifact that could be handed to Android.

This section must cover:

- compile preparation
- compile job submission
- inference and live-run evidence
- profile / performance evidence where available
- deployment package download
- Android-ready bundle materialization

**What this section must answer**

- What did AI Hub add beyond local quantization?
- Why was AI Hub compile required before Android promotion?
- What records were kept as proof?
- How was `precompiled_qnn_onnx` turned into an Android-consumable bundle?

**Read these docs first**

- `[python-model-test] docs/workflows/aihub-overview.md`
- `[python-model-test] docs/workflows/aihub-rerun.md`
- `[python-model-test] docs/workflows/aihub-deployment.md`
- `[python-model-test] docs/workflows/android-handoff.md`
- `[python-model-test] docs/qnn/aihub-retained-lanes.md`
- `[python-model-test] docs/qnn/validation-log.md`
- `[python-model-test] src/aihub/README.md`
- `[BKMeeting] docs/qnn/qualcomm-official-pipeline-options.md`
- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`

**Historical supplements**

- `[python-model-test] docs/plans/archive/2026-05-11-aihub-option1-npu-pilots.md`
- `[python-model-test] docs/plans/archive/2026-05-20-aihub-deployment-packaging-plan.md`
- `[python-model-test] docs/plans/archive/2026-05-20-aihub-deployment-packaging-results.md`

**Required substructure inside the report**

1. `Why compile after local golden pass`
2. `AI Hub compile inputs`
3. `Inference and profile proof on target device family`
4. `Deployment package contents`
5. `Android-ready bundle synthesis`

### 8. Official Qualcomm Android NPU Options And Why This Project Chose One

**Purpose**

This section must explicitly compare the official deployment options and explain why the project selected its final lane.

The report must mention all three directions:

1. `AI Hub Workbench -> precompiled_qnn_onnx -> ONNX Runtime Android`
2. `QPM3 / QAIRT local -> custom ORT Android + QNN EP -> QDQ ONNX`
3. `AI Hub -> QNN-native artifact -> direct QAIRT / AI Engine Direct`

**What this section must answer**

- How many official paths were considered?
- What are the strengths and weaknesses of each?
- Why is the chosen lane the best fit for BKMeeting?
- Why was the legacy custom ORT Android QNN integration considered too old?

**Read these docs first**

- `[BKMeeting] docs/qnn/qualcomm-official-pipeline-options.md`
- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[python-model-test] docs/workflows/aihub-overview.md`
- `[python-model-test] docs/workflows/android-handoff.md`

**Best output for this section**

- one comparison table
- one narrative subsection on why `Option 1` became the shipping path
- one narrative subsection on why `Option 2` remained useful historically but was not the final mainline

### 9. Android Integration And Snapdragon 8 Gen 2 Bring-Up

**Purpose**

Explain how the compiled artifacts were brought into the Java Android app and then proven on a real Snapdragon device.

This section must cover:

- Android bundle sync
- `cpuCompat` vs `qnnOfficialArm64`
- runtime packaging contract
- provider options
- strict tests
- smoke tests
- user-like flow

**What this section must answer**

- How did the app consume the Python-produced artifacts?
- What changed in the official Android QNN flavor?
- How was Snapdragon 8 Gen 2 specifically handled?
- What proof showed the app really used the NPU?

**Read these docs first**

- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[BKMeeting] docs/architecture/runtime-config.md`
- `[BKMeeting] docs/architecture/testing.md`
- `[BKMeeting] docs/qnn/validation-log.md`
- `[python-model-test] docs/workflows/android-handoff.md`
- `[python-model-test] docs/architecture/bundle-contract.md`

**Historical supplements**

- `[BKMeeting] docs/plans/archive/2026-05-10-qnn-runtime-package-device-validation.md`
- `[BKMeeting] docs/plans/archive/2026-05-20-aihub-precompiled-onnx-android-integration.md`
- `[BKMeeting] docs/plans/archive/2026-05-20-aihub-precompiled-onnx-android-integration-results.md`

### 10. Final Results, Trade-Offs, And Current Winner Lanes

**Purpose**

Turn the whole project into clear engineering conclusions.

This section should summarize:

- final winner lanes
- fallback lanes
- where speed improved
- where quality was protected
- which trade-offs were rejected

**What this section must answer**

- Which lanes won for Zipformer and VPCD?
- Which runtime strategy won for VPCD?
- What got faster?
- What stayed CPU-side?
- What remains unresolved?

**Read these docs first**

- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`
- `[BKMeeting] docs/qnn/validation-log.md`
- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[python-model-test] docs/qnn/aihub-retained-lanes.md`
- `[python-model-test] docs/qnn/model-quantization.md`

**Best output for this section**

- one final lane table
- one trade-off table
- one “what remains for future work” subsection

### 11. Future Work

**Purpose**

Close the report honestly.

This section should distinguish:

- work that is clearly still needed
- work that is optional but strategic
- work that is intentionally retired

**Read these docs first**

- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`
- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/qnn/validation-log.md`
- `[python-model-test] docs/qnn/model-quantization.md`
- `[python-model-test] docs/qnn/aihub-retained-lanes.md`

### 12. Appendices

**Purpose**

Keep raw evidence out of the main flow but available to the reader.

Suggested appendices:

- command timeline
- benchmark tables
- lane matrix summary
- artifact directory map
- glossary of model / runtime / compile terms

**Read these docs first**

- `[BKMeeting] docs/architecture/testing.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[BKMeeting] docs/qnn/validation-log.md`
- `[BKMeeting] docs/improvement-process/phase1-...` through `phase8-...`
- `[python-model-test] docs/workflows/export-verify-smoke.md`
- `[python-model-test] docs/workflows/aihub-rerun.md`
- `[python-model-test] docs/workflows/aihub-deployment.md`
- `[python-model-test] docs/workflows/android-handoff.md`

---

## Writing Workflow Plan

### Phase A: Build the source pack

**Goal**

Collect all required docs and freeze the reading order before drafting prose.

**Do this**

1. Read all canonical `BKMeeting` docs needed for architecture, runtime, and QNN
2. Read all canonical `python-model-test` docs needed for bundle, quantization, AI Hub, and handoff
3. Read `BKMeeting/docs/improvement-process/` in phase order
4. Read only the historical plan docs needed to fill gaps in the quantization story

**Output**

- one working note with:
  - lane names
  - artifact names
  - compile targets
  - final winner / fallback mapping

### Phase B: Draft the stable architecture chapters first

**Goal**

Write the parts that should not depend on the detailed phase chronology.

**Write in this order**

1. `Project Scope And Success Criteria`
2. `System Architecture And Repo Split`
3. `Official Qualcomm Android NPU Options`

**Why this order**

- it creates the stable vocabulary needed for the rest of the report

### Phase C: Draft the chronology chapters

**Goal**

Write the journey from baseline to working system.

**Write in this order**

1. `Project Journey From Zero`
2. `Realtime Improvement Process On Android`
3. `Final Results And Trade-Offs`

**Why this order**

- the chronology explains why the later quantization and NPU work happened the way it did

### Phase D: Draft the deepest technical chapters

**Goal**

Write the two chapters that carry the most technical weight:

- local quantization
- AI Hub compile and deployment

**Write in this order**

1. `Model Quantization Pipeline In Python`
2. `Qualcomm AI Hub Compile, Profile, And Deployment Pipeline`
3. `Android Integration And Snapdragon 8 Gen 2 Bring-Up`

**Why this order**

- the second chapter depends on the first
- the Android handoff chapter depends on both

### Phase E: Finish the report shell

**Goal**

Close the document with summary and forward-looking sections.

**Write in this order**

1. `Executive Summary`
2. `Future Work`
3. `Appendices`

**Why this order**

- the executive summary is easiest to write after the evidence chapters are complete

---

## Minimum Reading Packs By Topic

### If writing the Android architecture part

Read:

- `[BKMeeting] docs/architecture/overview.md`
- `[BKMeeting] docs/architecture/runtime-config.md`
- `[BKMeeting] docs/architecture/testing.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[python-model-test] docs/architecture/overview.md`
- `[python-model-test] docs/architecture/bundle-contract.md`

### If writing the project chronology part

Read:

- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/improvement-process/phase1-2026-05-23-valid-output-length.md`
- `[BKMeeting] docs/improvement-process/phase2-2026-05-23-incremental-partial-decode.md`
- `[BKMeeting] docs/improvement-process/phase3-2026-05-23-first-partial-and-partial-policy.md`
- `[BKMeeting] docs/improvement-process/phase4-2026-05-23-pipeline-decoupling-and-partial-coalescing.md`
- `[BKMeeting] docs/improvement-process/phase5-2026-05-23-dsp-buffering-and-allocation-cleanup.md`
- `[BKMeeting] docs/improvement-process/phase6-2026-05-24-final-path-and-punctuation-promotion.md`
- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`

### If writing the quantization chapter

Read:

- `[python-model-test] docs/architecture/bundle-contract.md`
- `[python-model-test] docs/workflows/export-verify-smoke.md`
- `[python-model-test] docs/qnn/preflight.md`
- `[python-model-test] docs/qnn/model-quantization.md`
- `[python-model-test] docs/qnn/aihub-retained-lanes.md`
- `[python-model-test] src/quantize/README.md`
- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`
- `[BKMeeting] docs/improvement-process/phase8-2026-05-25-vpcd-realtime-acceleration.md`

### If writing the AI Hub compile / profile / inference chapter

Read:

- `[python-model-test] docs/workflows/aihub-overview.md`
- `[python-model-test] docs/workflows/aihub-rerun.md`
- `[python-model-test] docs/workflows/aihub-deployment.md`
- `[python-model-test] docs/workflows/android-handoff.md`
- `[python-model-test] docs/qnn/aihub-retained-lanes.md`
- `[BKMeeting] docs/qnn/qualcomm-official-pipeline-options.md`
- `[BKMeeting] docs/improvement-process/phase7-2026-05-24-quantization-and-artifact-refresh.md`

### If writing the Qualcomm-official options chapter

Read:

- `[BKMeeting] docs/qnn/qualcomm-official-pipeline-options.md`
- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[python-model-test] docs/workflows/aihub-overview.md`
- `[python-model-test] docs/workflows/android-handoff.md`

### If writing the Android NPU deployment chapter

Read:

- `[BKMeeting] docs/qnn/android-qnn-official-migration.md`
- `[BKMeeting] docs/qnn/playbook.md`
- `[BKMeeting] docs/qnn/validation-log.md`
- `[BKMeeting] docs/architecture/testing.md`
- `[python-model-test] docs/workflows/android-handoff.md`
- `[python-model-test] docs/architecture/bundle-contract.md`

---

## Quality Bar For The Final Report

The finished report should satisfy all of these:

1. It explains the full project, not only the final lane.
2. It makes the two-repo split obvious.
3. It tells the Android optimization story and the model-quantization story as two linked tracks.
4. It explains both model families separately:
   - `Zipformer`
   - `VPCD`
5. It explicitly compares multiple official Qualcomm deployment options before justifying the chosen one.
6. It describes the Python pipeline in enough detail that a technical reader can understand:
   - data preparation
   - calibration
   - quantize
   - compile
   - inference
   - profile
   - Android handoff
7. It ends with a clear statement of:
   - current best lanes
   - safe fallbacks
   - remaining gaps

## Recommended Next Step

Use this plan to write the report in two passes:

1. `Pass 1`
   - architecture + chronology + final outcomes
2. `Pass 2`
   - deep quantization + AI Hub + Android NPU deployment chapters

This keeps the report readable while still preserving the full technical depth of the project.
