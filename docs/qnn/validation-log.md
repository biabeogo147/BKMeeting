# QNN Validation Log

This file keeps only the live checkpoints that still matter to the current repo.

For the maintained runbook, use `docs/qnn/playbook.md`.
For the canonical migration and runtime contract, use `docs/qnn/android-qnn-official-migration.md`.

## 2026-06-22: strict single-APK release path closed as no-go

This checkpoint records why `qnnOfficialArm64` release stays split-delivery based.

### What was verified

- `app/build.gradle.kts` still wires `modelassets` as an install-time asset pack for bundle flows
- local release artifact sizes already exceed a practical monolithic-APK path:
  - `app-qnnOfficialArm64-release.aab` about `3.13 GB`
  - extracted `modelassets-master.apk` about `3.53 GB`
  - prior monolithic debug APK about `4.45 GB`
- direct single-APK install / parse attempts failed on device
- standard split install also failed on the large asset split until that split was handled separately, which confirmed the deliverable shape is still split-package based

### Current interpretation

- the supported offline release truth is `AAB -> split/APKS delivery`
- `:app:assembleQnnOfficialArm64Release` should not be treated as a product deliverable
- any future one-file APK project must first change packaging architecture, payload size, or distribution constraints

## 2026-05-23: emulator realtime-partial contract re-proved

This checkpoint re-proves the shared app UX contract on the maintained `cpuCompat` surface.

### What was verified

- `:app:testCpuCompatDebugUnitTest`
- `:app:assembleCpuCompatDebug`
- `:app:assembleCpuCompatDebugAndroidTest`
- `SampleFlowInstrumentationTest#runSample_emitsPartialBeforeFinalResult_withDefaultConfig`
- `CpuCompatLaneSmokeTest`

### User-flow proof

Manual emulator QA now shows:

- `tv_realtime` becomes non-empty while state is still `RUNNING`
- `tv_final` remains empty during that partial stage
- after completion, state becomes `STOPPED`
- `tv_realtime` clears and `tv_final` contains the punctuated result

Artifacts kept for this checkpoint:

- `artifacts/android-ui/20260523-decodepartial-final/ui-initial.xml`
- `artifacts/android-ui/20260523-decodepartial-final/ui-mid.xml`
- `artifacts/android-ui/20260523-decodepartial-final/ui-final.xml`
- `artifacts/android-ui/20260523-decodepartial-final/logcat.txt`

## 2026-05-22: official Android QNN lane green after cleanup

This checkpoint closes the migration and repo-cleanup phase on the live Snapdragon lane.

### What was verified

- local preflight:
  - `powershell -ExecutionPolicy Bypass -File .\tools\qnn\check-local-qnn-prereqs.ps1 -RequireBuiltArtifacts`
- local builds:
  - `:app:testCpuCompatDebugUnitTest`
  - `:app:testQnnOfficialArm64DebugUnitTest`
  - `:app:assembleCpuCompatDebug`
  - `:app:assembleQnnOfficialArm64Debug`
  - `:app:assembleQnnOfficialArm64DebugAndroidTest`
- on Snapdragon 8 Gen 2:
  - `AiHubZipformerQnnHtpStrictDeviceTest`
  - `AiHubVpcdQnnHtpStrictDeviceTest`
  - `QnnOfficialPrecompiledLaneSmokeTest`

### Artifacts kept for this checkpoint

- `artifacts/official-device-validation/20260522-phase3-cleanup-precompiled-strict/11-precompiled-asr-strict.log`
- `artifacts/official-device-validation/20260522-phase3-cleanup-summary.md`

### Current interpretation

- the shipping proof for QNN lives in the official app lane, not in standalone native probe parity
- the repo's live Android NPU story is now:
  - `cpuCompat` for emulator and CPU-safe work
  - `qnnOfficialArm64` for Snapdragon validation and deployment
