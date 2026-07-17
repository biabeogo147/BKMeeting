# Qualcomm Device Cloud Appium CPU-NPU Benchmark Implementation Plan

**Status:** Active

**Goal:** Build a minimal BKMeeting Android harness and Appium package that measure FP32 CPU, AIMET QDQ CPU, and compiled QNN HTP NPU model performance on one physical device per model.

**Scope:** Add a slim benchmark build, model-level runner, minimal activity, Appium automation, packaging, tests, and physical-device evidence. Do not change the production UI, deployment defaults, model recipes, or AI Hub compiled bytes.

**Counterpart plan:** `quantized-viet-asr-model/docs/plans/active/2026-07-17-qdc-appium-cpu-npu-benchmark.md`.

## Options Considered

| Approach | Advantages | Trade-offs | Decision |
|---|---|---|---|
| Put the complete workflow in the model repository | Keeps Python automation together | Does not validate the Android runtime shipped by BKMeeting | Rejected |
| Put model generation and Android execution in BKMeeting | One repository at run time | Duplicates upstream quantization and provenance logic | Rejected |
| Split model and Android ownership | Uses each repository as its existing source of truth | Requires a versioned payload/result contract | Selected |

## Selected Approach

BKMeeting provides one slim `qnnOfficialArm64Benchmark` APK and two sequential model-specific Appium packages. The activity executes one configuration per fresh process; Appium balances the order across three repetitions and captures machine-readable results. The sibling `quantized-viet-asr-model` repository supplies model payloads and consumes final evidence by checksum.

## Expected Repository Changes

- `app/src/benchmark/`: benchmark activity, request/result contract, tensor reader, statistics, and runner.
- `app/build.gradle`: slim benchmark build type that excludes production model assets.
- `tools/qdc-appium/`: Appium test, package builder, fake-device tests, and result collection.
- `build/qdc-appium/`: ignored APKs, ZIP64 packages, and raw QDC logs.

## Canonical Docs To Update

- `docs/qnn/playbook.md`: local build, physical smoke, and Automated Job procedure.
- `docs/architecture/testing.md`: define model-level benchmark boundaries and validity rules.
- `docs/README.md`: link the Appium benchmark workflow.
- A focused QDC Appium document may be added because no current canonical document owns test-package structure and result contracts; it must be indexed in `docs/README.md`.

## Tasks

- [x] Add failing tests and implement the benchmark request/result/statistics contract.
- [x] Add failing tests and implement raw tensor loading and CPU/QNN session execution.
- [x] Add the slim benchmark build and minimal activity without production model assets.
- [x] Add failing tests and implement Appium scheduling, device orchestration, validation, and ZIP64 packaging.
- [ ] Build and locally verify the APK and both model-specific packages.
- [x] Update canonical Android/QNN documentation.
- [x] Run all local gates and commit the source checkpoint.
- [ ] Run Interactive Session smoke and both QDC Automated Jobs when access is provided.
- [ ] Archive this plan only after device evidence is canonicalized.

## Verification Gates

- `./gradlew :app:testCpuCompatDebugUnitTest` — expected: shared CPU contracts pass.
- `./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest` — expected: benchmark contracts pass.
- `./gradlew :app:verifyQnnRuntimePackageInputs` — expected: QNN 2.45 inputs are valid.
- `./gradlew :app:assembleQnnOfficialArm64Benchmark` — expected: slim APK builds without production model assets.
- Appium fake-device and ZIP structure tests — expected: nine launches and ZIP64-compatible packages.
- `git diff --check` and documentation integrity checks — expected: no violations.

## Progress Log

- 2026-07-17: Confirmed the clean BKMeeting worktree at committed and pushed SHA `8dbd70256b71429ecac8a58cb6df45429990efb9`; no empty checkpoint commit was created. Created this plan before any benchmark tracked change.
- 2026-07-17: Added balanced schedule, request/statistics/raw-tensor contracts, fresh-process timing engine, strict CPU/QNN session creation, minimal benchmark activity, Appium orchestration, and ZIP64 packaging. `testQnnOfficialArm64BenchmarkUnitTest` and `assembleQnnOfficialArm64Benchmark` pass; the 97,104,094-byte APK contains no ONNX/model payload.
- 2026-07-17: Added payload/file checksum verification before ONNX Runtime session creation, separated session creation timing from checksum work, locked configuration-to-representation/provider/directory mapping, and added same-device/same-payload Appium result validation.
- 2026-07-17: All four Gradle gates and four fake-adb/Appium package tests pass. Canonical documentation integrity passes; the built APK contains zero model entries and 18 QNN/ONNX Runtime package entries.
- 2026-07-17: Real Zipformer/VPCD ZIPs and emulator/device smoke remain blocked on upstream payloads. Android finite-output smoke is not treated as transcript/top-1 quality evidence; final aggregation will remain invalid until the upstream model-specific quality contract is attached.
- 2026-07-17: Committed the verified Android/Appium source checkpoint as `ee96d7b`. Python caches were removed from the commit and repository ignore rules now prevent them from entering later QDC package work.

## Completion

Fill this section only after every task and required gate passes.

**Completion Status:** Active

**Verification Evidence:** Pending.

**Canonical Docs Updated:** Pending.

**Repository Update Notes:** Pending.
