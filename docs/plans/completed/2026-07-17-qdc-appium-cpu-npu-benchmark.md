# Qualcomm Device Cloud Appium CPU-NPU Benchmark Implementation Plan

**Status:** Completed

**Goal:** Build a minimal BKMeeting Android harness and Appium package that measure FP32 CPU, AIMET QDQ CPU, and compiled QNN HTP NPU model performance on one physical device per model.

**Scope:** Add a slim benchmark build, model-level runner, minimal activity, Appium automation, packaging, tests, and physical-device evidence. Do not change the production UI, deployment defaults, model recipes, or AI Hub compiled bytes.

**Counterpart plan:** `quantized-viet-asr-model/docs/plans/completed/2026-07-17-qdc-appium-cpu-npu-benchmark.md`.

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

- `docs/qualcomm-npu-operations.md`: local build, physical smoke, and Automated Job procedure.
- `docs/testing.md`: define model-level benchmark boundaries and validity rules.
- `docs/README.md`: link the Appium benchmark workflow.
- `docs/qdc-appium-benchmark.md`: own test-package structure and result contracts; it is indexed in `docs/README.md`.

## Tasks

- [x] Add failing tests and implement the benchmark request/result/statistics contract.
- [x] Add failing tests and implement raw tensor loading and CPU/QNN session execution.
- [x] Add the slim benchmark build and minimal activity without production model assets.
- [x] Add failing tests and implement Appium scheduling, device orchestration, validation, and ZIP64 packaging.
- [x] Build and locally verify the APK and both model-specific packages.
- [x] Update canonical Android/QNN documentation.
- [x] Re-run all local gates and commit the corrected source/package checkpoint.
- [x] Run both QDC Automated Jobs; use the complete Zipformer job as smoke and measurement before submitting VPCD.
- [x] Archive this plan only after device evidence is canonicalized.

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
- 2026-07-17: QDC portal capability was verified without creating a job: Android APK and Appium Python ZIP are separate uploads, saved assets are supported, and the available selected target is Snapdragon 8 Gen 2 HDK8550 with a 120-minute per-device limit. No device time was consumed. The eventual Appium capability and device fingerprint establish Android 14/API 34; the portal label `Android U` is not treated as Android 16 evidence.
- 2026-07-17: Pre-device contract review found two blockers in the current harness: `quality_contract` is emitted as `finite-model-output` instead of model-specific parity, and `strict_npu` is inferred from the request rather than backed by validation profiling. These must be fixed under focused tests before rebuilding the APK and packages.
- 2026-07-17: Upgraded result schema to record model-specific quality details, requested provider, HTP backend, disabled CPU fallback, profiler artifact/checksum, and observed QNN Execution Provider placement. Zipformer validates five retained emitted-token/transcript outputs; VPCD validates 25 teacher-forced top-1 decisions without claiming a full autoregressive result.
- 2026-07-17: Full CPU and benchmark JVM gates, QNN runtime package verification, APK assembly, and Appium unit tests pass. The APK contains no production modelassets. Generated package checksums are APK `f537cd89...7078`, Zipformer ZIP `36d0aa69...d282`, and VPCD ZIP `95bf4e3b...380f`; all archives pass integrity checks.
- 2026-07-18: Reproduced QDC job 704301 package collection with only extracted `tests/` on `sys.path`; RED was 4 failed/3 passed, including the exact `ModuleNotFoundError: No module named 'qdc_benchmark'`, absent NPU profile pulls, and missing path/checksum rejection. The entrypoint now bootstraps its extracted package root, and orchestration preserves nine-result validation before pulling three path-confined, SHA-256-verified ONNX Runtime profiles into `/qdc/logs/<model>/raw/profiles/`. Focused Appium unit tests pass 7/7, the isolated generated-package collection smoke passes 1/1, documentation integrity scans 24 canonical files with zero warnings, and `git diff --check` passes.
- 2026-07-18: QDC job `704301` ended during pytest collection after 1 billed minute and never reached Appium, APK, model, CPU, or NPU execution. Rebuilt the verified packages after the import/profile fix: APK SHA-256 `f537cd89...7078`, Zipformer ZIP `58aaf255...6e58`, and VPCD ZIP `400bab61...67a`. Both ZIP64 archives pass full CRC checks, contain the fixed entrypoint, and preserve the validated payload manifests.
- 2026-07-18: Re-ran the corrected host gates before upload. Both Android unit-test variants, QNN runtime package verification, benchmark APK assembly, all seven Appium unit tests, isolated extracted-package collection, documentation integrity, and `git diff --check` pass. The model repository passes `91 passed, 2 skipped` with a workspace `--basetemp`; the default Windows temporary directory remains inaccessible and is not a source failure.
- 2026-07-18: QDC retry job `704360` collected the packaged test successfully but failed before WebDriver session creation because the harness called the Appium root URL and QDC maps WebDriver at `/wd/hub`. Added a RED/GREEN regression test, changed the default to the Qualcomm-documented `http://127.0.0.1:4723/wd/hub`, and re-ran all Android, Appium, documentation, and diff gates. Rebuilt archives pass full CRC and contain the corrected endpoint: Zipformer SHA-256 `bef61d50...13e9`; VPCD SHA-256 `9c7d69e8...10c3`.
- 2026-07-18: QDC job `704366` reached Appium, pushed the complete Zipformer payload, launched the benchmark activity, and exposed an ONNX Runtime Android 1.24.3 initialization failure before the first FP32 inference. The payload has no external tensor data; the failure occurred while `ALL_OPT` reprocessed an already-prepared control-flow graph. Added a RED/GREEN benchmark policy test and set both measured and placement sessions to `NO_OPT`, preserving prepared/QDQ graph bytes without changing production runtime optimization.
- 2026-07-18: Re-ran both Android unit variants, QNN package verification, benchmark APK assembly, eight Appium unit tests, canonical documentation integrity, archive inspection, and `git diff --check`; all pass. The replacement APK contains zero model entries, is 97,206,286 bytes, and has SHA-256 `c9688dc9...7992`. The already-verified Zipformer payload ZIP remains unchanged at SHA-256 `bef61d50...13e9`.
- 2026-07-18: QDC job `704377` completed the first FP32 CPU and AIMET QDQ CPU launches, each with 100 measured inferences, then failed after the measured NPU run when the separate placement-validation session loaded `EPContext`. Android evidence identifies missing QNN provider option `profiling_file_path` while `profiling_level=basic`; this is a proof-session configuration failure, not an artifact incompatibility or measured-session fallback. Added a RED/GREEN benchmark configurer test and supply a payload-confined QNN CSV path while retaining the ONNX Runtime JSON provider-event proof.
- 2026-07-18: Re-ran all four Android gates, eight Appium unit tests, documentation integrity, slim-APK inspection, and diff validation after the QNN profiler fix; all pass. Replacement APK SHA-256 is `10bd98ae...31c1`, size 97,207,646 bytes, with zero model entries. Zipformer/VPCD payload ZIPs remain byte-identical because this correction is Android-only.
- 2026-07-18: QDC Zipformer job `704393` passed the complete nine-process Appium schedule on Snapdragon 8 Gen 2 HDK8550. Downloaded evidence contains 900 measured inferences, three QNN placement profiles, transcript parity `5/5`, strict `libQnnHtp.so` execution with CPU fallback disabled, and one consistent device/payload fingerprint. At this checkpoint VPCD job `704409` was still running on the same target class.
- 2026-07-18: QDC VPCD job `704409` passed with 900 measured inferences, three checksum-verified NPU profiles, teacher-forced top-1 `25/25`, strict HTP placement and one consistent device/payload fingerprint. Both model comparisons are valid; VPCD uses a second physical HDK serial, so cross-model latency is not treated as same-device evidence.
- 2026-07-18: Synchronized the Android benchmark and Qualcomm operations guides with final CPU/NPU medians, job links, device truth, quality boundaries and upstream canonical report. Raw QDC results remain ignored build evidence.
- 2026-07-18: Final verification reran all 61 Gradle tasks successfully, including both unit variants, QNN runtime input verification and benchmark APK assembly. Appium tests passed `8/8`; both ZIPs passed complete archive reads; the rebuilt APK contains zero model entries; documentation integrity scanned 24 canonical files with zero warnings; naming/path/secret and whitespace gates passed.

## Completion

Fill this section only after every task and required gate passes.

**Completion Status:** Completed on 2026-07-18.

**Verification Evidence:** QDC jobs `704393` and `704409` passed on Snapdragon 8 Gen 2 HDK8550 targets. Each model produced nine results, 900 timed calls and three checksum-verified QNN profiles. Device logs prove Android 14/API 34, `libQnnHtpV73Skel.so` on CDSP and strict no-fallback execution. Fresh Gradle, Appium, archive, APK, documentation-integrity, naming/path/secret and diff gates passed.

**Canonical Docs Updated:** `docs/qdc-appium-benchmark.md` records the complete execution contract and device summary. `docs/qualcomm-npu-operations.md` records current jobs, speedups, quality and placement evidence. The full statistical report remains owned by `<QUANTIZED_MODEL_ROOT>/docs/evidence/2026-07-17-qdc-appium-cpu-npu-performance.md`.

**Repository Update Notes:** Android/Appium fixes were committed at four source checkpoints before successful jobs. This closure commits documentation and plan lifecycle only. Production UI, provider defaults, modelassets and deployment behavior remain unchanged; generated APKs, ZIPs and raw logs stay ignored.
