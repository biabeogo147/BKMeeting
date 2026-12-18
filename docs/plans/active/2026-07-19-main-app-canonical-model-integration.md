# Main App Canonical Model Integration

## Status

Active

## Goal

Refactor BKMeeting so the main app and benchmark consume one manifest-v2 canonical model repository, remove legacy model identities and selectors, package the correct subset per runtime surface, and validate strict Qualcomm HTP execution on a physical QDC device.

## Scope

- Replace catalogs, namespaces, and legacy bundle parsing with a shared artifact repository and resolver.
- Remove ASR and punctuation model selectors; build variants select canonical artifacts.
- Package FP32 only for `cpuCompat`, post-compile NPU plus CPU support for `qnnOfficialArm64`, and keep the benchmark APK model-free.
- Make Appium packaging read the same model repository and compare only FP32 CPU with EPContext NPU.
- Validate five component fixtures per model and ten bundled app samples on Qualcomm hardware.

`docs/report/**`, historical evidence, and completed plans remain unchanged.

## Options Considered

1. Rename current asset folders and keep catalogs. Rejected because hardcoded paths and duplicate runtime truth remain.
2. Share modelassets but retain separate main/benchmark resolvers. Rejected because component role and checksum interpretation can still diverge.
3. Use one manifest-driven runtime boundary for main and benchmark. Selected because build policy, provider placement, packaging, and diagnostics become explicit and testable.

## Canonical Docs

- `docs/architecture.md`
- `docs/android/source-code-guide.md`
- `docs/android/runtime-configuration.md`
- `docs/android/testing.md`
- `docs/android/qualcomm-npu-operations.md`
- `docs/benchmarking/qdc-appium-benchmark.md`
- `modelassets/README.md`
- `docs/evidence/2026-07-19-canonical-model-main-app-integration.md`

## Tasks

- [x] Snapshot `docs/report/**` hashes and add failing runtime, manifest, packaging, UI, and benchmark contracts.
- [x] Implement manifest-v2-only artifact index, repository, descriptors, runtime-surface policy, and component resolver.
- [x] Remove legacy catalogs, paths, manifests, model selectors, and silent fallback behavior.
- [x] Filter model assets per build surface and keep benchmark APK model-free.
- [x] Refactor Appium packaging and benchmark scheduling to consume only the shared FP32/NPU repository artifacts.
- [x] Run host unit, integration, Gradle, package, documentation, naming, and secret gates.
- [x] Document and verify the distinct QDC build/upload workflows for CPU APK, model-free benchmark APK plus Appium ZIP, and main-app QNN bundle splits.
- [ ] Open QDC only after host-ready; run strict component, app-flow, fail-fast, and benchmark smoke validation.
- [ ] Record evidence, verify report hashes, and move this plan to `completed/`.

## Verification Gates

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:testQnnOfficialArm64BenchmarkUnitTest
./gradlew :app:verifyQnnRuntimePackageInputs
./gradlew :app:verifyModelRepository
./gradlew :app:assembleCpuCompatDebug
./gradlew :app:assembleQnnOfficialArm64Benchmark
./gradlew :app:bundleQnnOfficialArm64Debug
python -m pytest tools/qdc-appium/tests
git diff --check
```

Device acceptance requires strict HTP placement, fixture parity `5/5` for both models, and exact raw/final output parity `10/10` for bundled app samples.

## Progress Log

- 2026-07-19: Created the active plan before other tracked changes.
- 2026-07-19: Snapshotted 11 `docs/report/**` files at aggregate SHA-256 `64bc7515deaabca4c461e2329a216ffce52184b85399b8bcf4e340e21e90a9d3`; added manifest, policy, resolver, UI, packaging, and benchmark contracts.
- 2026-07-19: Replaced model catalogs and bundle namespaces with `ModelArtifactRepository`, manifest v2, build-surface policy, and component-level provider truth. CPU and QNN unit gates passed.
- 2026-07-19: Removed model selectors and silent punctuation fallback; QNN failures now block the session with artifact/component diagnostics.
- 2026-07-19: Verified CPU APK contains two FP32 primary models and no NPU external data; QNN AAB base contains no models while the install-time pack contains two compiled primary models and two `model.bin` files; benchmark APK contains no model bytes.
- 2026-07-19: Appium packages now filter the shared repository to FP32 CPU and EPContext NPU only, execute six fresh processes/model, and pass 8 host unit tests. Generated ZIP sizes are approximately 185 MB for Zipformer and 2.51 GB for VPCD.
- 2026-07-19: Added reproducible main-application evidence for all ten bundled audio samples. CPU and QNN instrumentation emit raw/final JSON with exact canonical artifact IDs and primary checksums; the host comparator rejects any character-level output mismatch.
- 2026-07-19: Re-ran every host Gradle/package gate, both Android-test APK builds, 10 Appium host tests, documentation integrity, current-identity scan, `docs/report/**` diff protection, and `git diff --check`; all passed. Prepared the signed QNN split archive locally without opening a device session.
- 2026-07-19: QDC Automated Job `704739` stopped at the first Zipformer CPU launch. Device log proved the request was present but fixture tensor paths were resolved from the outer benchmark directory instead of the canonical repository root. Added a regression contract and corrected fixture verification/loading without changing model bytes or runtime policy; VPCD was intentionally not submitted.
- 2026-07-19: Rebuilt the model-free benchmark APK after the fixture-root fix. Focused/full benchmark unit gates, model/QNN package verification, 10 Appium host tests, documentation integrity, report protection, and diff checks passed.
- 2026-07-19: QDC Automated Jobs `704740` and `704742` passed on Snapdragon 8 Gen 2 HDK8550. Both comparisons contain three FP32 CPU and three strict QNN HTP processes with 100 timed inferences/process, passed model quality contracts, disabled NPU CPU fallback, and observed HTP execution.
- 2026-07-19: Canonical model-level median CPU/NPU speedups are `1.255×` for the Zipformer encoder and `3.780×` for one VPCD invocation. Main-app exact-output `10/10` and fail-fast physical-device gates remain open.
- 2026-07-19: Interactive Session `704755` passed strict HTP load with retained checksums and CDSP/HTP v73 proof. CPU completed ten app samples in `1126.091 s`; NPU completed them in `385.502 s` and repeated in `393.335 s`.
- 2026-07-19: NPU repeats matched each other `10/10`, but CPU versus NPU exact raw/final parity was `8/10`. Deterministic mismatches occurred on samples 1 and 8, so the artifact is not promoted and this plan remains active.
- 2026-07-20: Documented separate QDC package lanes for CPU control, the model-free benchmark APK plus one model-specific Appium ZIP, and the main-app QNN AAB converted to installable APKS. All seven documented Gradle tasks passed; Bundletool recreated the split set using JDK 21; inventory found 45 model-repository entries in the CPU APK, zero in the benchmark APK, and both the modelassets/ARM64 splits in the APKS. Appium package unit tests passed `10/10`.

## Completion Evidence

Blocked from completion by exact main-app parity (`8/10`, required `10/10`) and
the remaining controlled fail-fast diagnostic gate.

## Repository Update Notes

No push or Git-history rewrite is authorized. The user-provided QDC key is runtime-only and must never be read, logged, tracked, or uploaded.
