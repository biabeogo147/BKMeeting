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
- `docs/source-code-guide.md`
- `docs/runtime-configuration.md`
- `docs/testing.md`
- `docs/qualcomm-npu-operations.md`
- `docs/qdc-appium-benchmark.md`
- `modelassets/README.md`
- `docs/evidence/2026-07-19-canonical-model-main-app-integration.md`

## Tasks

- [ ] Snapshot `docs/report/**` hashes and add failing runtime, manifest, packaging, UI, and benchmark contracts.
- [ ] Implement manifest-v2-only artifact index, repository, descriptors, runtime-surface policy, and component resolver.
- [ ] Remove legacy catalogs, paths, manifests, model selectors, and silent fallback behavior.
- [ ] Filter model assets per build surface and keep benchmark APK model-free.
- [ ] Refactor Appium packaging and benchmark scheduling to consume the shared repository without QDQ.
- [ ] Run host unit, integration, Gradle, package, documentation, naming, and secret gates.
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

## Completion Evidence

Pending.

## Repository Update Notes

No push or Git-history rewrite is authorized. The user-provided QDC key is runtime-only and must never be read, logged, tracked, or uploaded.
