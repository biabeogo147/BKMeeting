# Phase 5.6 Dual-Target Lane Detection Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make BKMeeting run correctly on both Android `arm64` device targets and local emulator targets, with the app automatically detecting the runtime environment and selecting the correct ASR and punctuation lane without manual spinner babysitting.

**Architecture:** Keep one Android app codepath, but separate packaging from lane selection. Use two maintained packaging surfaces: `cpuCompat` for emulator and CPU-safe local runs, and `qnnArm64` for Snapdragon/QNN validation. Inside the app, add an explicit runtime-environment detector and lane selector so `x86_64` emulator images that expose translated `arm64-v8a` are still classified as CPU-safe emulator targets rather than false QNN candidates.

**Tech Stack:** Android Java, Gradle Kotlin DSL, ONNX Runtime Android, custom QNN-enabled ORT Android AAR, Qualcomm QNN native libraries, Android emulator system properties, JUnit4, Android instrumentation tests, Play Asset Delivery `modelassets`.

---

## Current Starting Point

True as of 2026-05-21:

- The Android app already stages all six model namespaces into the debug APK:
  - `models/asr/zipformer/fp32`
  - `models/asr/zipformer/qnn_u16u8`
  - `models/asr/zipformer/precompiled_qnn_onnx`
  - `models/punctuation/vpcd/vpcd_balanced`
  - `models/punctuation/vpcd/qnn_fixed_1024x128`
  - `models/punctuation/vpcd/precompiled_qnn_onnx`
- The current custom ORT AAR under `app/libs/onnxruntime-release.aar` only contains:
  - `jni/arm64-v8a/libonnxruntime.so`
  - `jni/arm64-v8a/libonnxruntime4j_jni.so`
- The local emulator currently reports:
  - `ro.product.cpu.abi = x86_64`
  - `ro.product.cpu.abilist = x86_64,arm64-v8a`
  - `ro.kernel.qemu = 1`
  - `ro.build.fingerprint = google/sdk_gphone64_x86_64/...`
- That means the emulator does expose translated `arm64-v8a`, but it is still an emulator CPU target, not a Qualcomm HTP/NPU target.
- The current app can fail in two different ways:
  - stale split-install state can yield `Model not ready`
  - a clean reinstall can still crash on emulator because the arm64-only custom QNN ORT JNI is missing for `x86_64`
- Qualcomm-official AI Hub deployment remains the target path for real NPU proof:
  - `precompiled_qnn_onnx`
  - ONNX Runtime QNN EP
  - Snapdragon `arm64`

## Scope Lock

In scope:

- make local emulator runs use a CPU-safe runtime package without losing the Snapdragon/QNN path
- add a first-class detector that distinguishes:
  - emulator with translated `arm64`
  - physical `arm64` CPU-only package
  - physical `arm64` QNN-capable package
- auto-select default ASR and punctuation lanes based on that detector
- keep QNN validation lanes available, but stop treating them as universal defaults
- make wrong-package states fail clearly instead of crashing the process silently or surfacing only `Model not ready`
- document the supported matrix and the commands for each packaging surface

Out of scope:

- changing Python-side AI Hub artifact synthesis again
- reworking the six bundle namespaces
- claiming emulator is a valid Qualcomm NPU proof target
- removing the retained QDQ validation lanes

## Canonical Decisions

Lock these before implementation:

- `x86_64` plus translated `arm64-v8a` is **not** enough to qualify as a QNN lane target.
- Runtime classification must use more than ABI presence alone.
- The detector must consider at least:
  - primary ABI
  - supported ABI list
  - emulator markers such as `ro.kernel.qemu` / `Build.FINGERPRINT`
  - whether the installed packaging surface actually contains a QNN-capable runtime
- The maintained packaging split is:
  - `cpuCompat`
    - emulator-safe
    - CPU-safe `arm64` local sanity path
    - standard ORT Android runtime
  - `qnnArm64`
    - physical Snapdragon target only
    - custom QNN-enabled ORT AAR
    - QNN native libraries under `jniLibs/arm64-v8a`
- The maintained default lane matrix is:
  - `EMULATOR_TRANSLATED_ARM64`
    - ASR: `zipformer/fp32`
    - punctuation: `vpcd_balanced`
    - runtime: `CPU_ONLY`
  - `ARM64_CPU_COMPAT`
    - ASR: `zipformer/fp32`
    - punctuation: `vpcd_balanced`
    - runtime: `CPU_ONLY`
  - `ARM64_QNN_PACKAGED`
    - ASR: `zipformer/precompiled_qnn_onnx`
    - punctuation: `precompiled_qnn_onnx`
    - runtime: `AUTO_QNN_HTP_THEN_CPU`
- The retained QDQ lanes:
  - `zipformer/qnn_u16u8`
  - `vpcd/qnn_fixed_1024x128`
  stay available for explicit validation, but are not the automatic default lane.

## Planned File Map

### Runtime detection and lane policy

- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeTargetProfile.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeEnvironmentSnapshot.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeEnvironmentDetector.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeLaneDecision.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/DefaultLaneSelector.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/OrtRuntimeAvailabilityChecker.java`

### App wiring and UI visibility

- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/MainActivity.java`
- Modify: `BKMeeting/app/src/main/res/layout/activity_main.xml`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`

### Catalog and runtime helpers

- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`
- Modify if needed: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeConfig.java`

### Packaging

- Modify: `BKMeeting/app/build.gradle.kts`
- Modify: `BKMeeting/app/libs/README.md`
- Modify: `BKMeeting/app/src/main/jniLibs/README.md`

### Tests

- Create: `BKMeeting/app/src/test/java/com/navis/bkacs/runtime/RuntimeEnvironmentDetectorTest.java`
- Create: `BKMeeting/app/src/test/java/com/navis/bkacs/runtime/DefaultLaneSelectorTest.java`
- Create: `BKMeeting/app/src/test/java/com/navis/bkacs/runtime/OrtRuntimeAvailabilityCheckerTest.java`
- Modify: `BKMeeting/app/src/test/java/com/navis/bkacs/asr/catalog/AsrModelCatalogTest.java`
- Modify: `BKMeeting/app/src/test/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalogTest.java`
- Create: `BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Modify if needed: `BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/QnnInstrumentationTestSupport.java`

### Docs

- Modify: `BKMeeting/README.md`
- Modify: `BKMeeting/docs/qnn/playbook.md`
- Modify: `BKMeeting/docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md`

## Success Gates

Do not call Phase 5.6 complete until all of these are true:

- the app can classify the current target without relying on spinner defaults
- the detector correctly classifies `x86_64,arm64-v8a` plus `ro.kernel.qemu=1` as emulator CPU lane
- emulator and local CPU-safe runs do not depend on the arm64-only custom QNN AAR
- physical `arm64` QNN packaging still exists as a separate maintained surface
- wrong-package states no longer crash the process with `NoClassDefFoundError` / `UnsatisfiedLinkError`
- the selected lane is visible in logs and in-app state
- `cpuCompatDebug` can run `Test Sample` on emulator
- `qnnArm64Debug` remains buildable and keeps the QNN validation path intact

## Task 1: Write The Failing Detection And Lane-Selection Tests

**Files:**

- Create: `BKMeeting/app/src/test/java/com/navis/bkacs/runtime/RuntimeEnvironmentDetectorTest.java`
- Create: `BKMeeting/app/src/test/java/com/navis/bkacs/runtime/DefaultLaneSelectorTest.java`
- Modify: `BKMeeting/app/src/test/java/com/navis/bkacs/asr/catalog/AsrModelCatalogTest.java`
- Modify: `BKMeeting/app/src/test/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalogTest.java`

- [ ] **Step 1: Write a detector test for translated arm64 on emulator**

```java
@Test
public void detect_translatedArm64Emulator_asCpuEmulator() {
    RuntimeEnvironmentSnapshot snapshot = new RuntimeEnvironmentSnapshot(
            "x86_64",
            new String[]{"x86_64", "arm64-v8a"},
            true,
            false
    );
    Assert.assertEquals(
            RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64,
            RuntimeEnvironmentDetector.fromSnapshot(snapshot)
    );
}
```

- [ ] **Step 2: Write a detector test for physical arm64 QNN packaging**

```java
@Test
public void detect_arm64PhysicalQnnPackage_asQnnCandidate() {
    RuntimeEnvironmentSnapshot snapshot = new RuntimeEnvironmentSnapshot(
            "arm64-v8a",
            new String[]{"arm64-v8a"},
            false,
            true
    );
    Assert.assertEquals(
            RuntimeTargetProfile.ARM64_QNN_PACKAGED,
            RuntimeEnvironmentDetector.fromSnapshot(snapshot)
    );
}
```

- [ ] **Step 3: Write failing default-lane tests**

```java
Assert.assertEquals("zipformer/fp32", decision.asrModelName);
Assert.assertEquals("models/punctuation/vpcd/vpcd_balanced", decision.punctuationNamespace);
Assert.assertEquals(ExecutionMode.CPU_ONLY, decision.runtime.executionMode);
```

Also add the arm64-QNN expectation:

```java
Assert.assertEquals("zipformer/precompiled_qnn_onnx", decision.asrModelName);
Assert.assertEquals(ExecutionMode.AUTO_QNN_HTP_THEN_CPU, decision.runtime.executionMode);
```

- [ ] **Step 4: Run the focused unit tests and capture the failing baseline**

Run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*RuntimeEnvironmentDetectorTest" --tests "*DefaultLaneSelectorTest" --no-daemon
```

Expected: FAIL because the detector and lane selector do not exist yet.

- [ ] **Step 5: Commit the failing tests**

```bash
git add app/src/test/java/com/navis/bkacs/runtime app/src/test/java/com/navis/bkacs/asr/catalog app/src/test/java/com/navis/bkacs/postprocess/catalog
git commit -m "test: define dual-target lane detection expectations"
```

## Task 2: Implement Runtime Target Detection And Default Lane Selection

**Files:**

- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeTargetProfile.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeEnvironmentSnapshot.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeEnvironmentDetector.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/RuntimeLaneDecision.java`
- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/DefaultLaneSelector.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/catalog/AsrModelCatalog.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/catalog/PunctuationModelCatalog.java`

- [ ] **Step 1: Implement the target taxonomy**

Define a small enum such as:

```java
public enum RuntimeTargetProfile {
    EMULATOR_TRANSLATED_ARM64,
    ARM64_CPU_COMPAT,
    ARM64_QNN_PACKAGED,
    UNKNOWN_CPU_ONLY
}
```

- [ ] **Step 2: Implement the detector with explicit emulator heuristics**

At minimum, the detector should gate on:

```java
boolean primaryArm64 = "arm64-v8a".equals(primaryAbi);
boolean translatedArm64 = Arrays.asList(supportedAbis).contains("arm64-v8a");
boolean emulator = isQemu || fingerprint.contains("sdk_gphone") || hardware.contains("ranchu");
```

Decision rule:

```java
if (emulator && "x86_64".equals(primaryAbi) && translatedArm64) {
    return EMULATOR_TRANSLATED_ARM64;
}
```

- [ ] **Step 3: Implement the default lane selector**

Map target profile to app defaults:

```java
EMULATOR_TRANSLATED_ARM64 -> zipformer/fp32 + vpcd_balanced + CPU_ONLY
ARM64_CPU_COMPAT -> zipformer/fp32 + vpcd_balanced + CPU_ONLY
ARM64_QNN_PACKAGED -> precompiled_qnn_onnx + AUTO_QNN_HTP_THEN_CPU
```

Keep retained QDQ lanes discoverable, but mark them non-default.

- [ ] **Step 4: Run the unit tests and make them pass**

Run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*RuntimeEnvironmentDetectorTest" --tests "*DefaultLaneSelectorTest" --tests "*AsrModelCatalogTest" --tests "*PunctuationModelCatalogTest" --no-daemon
```

Expected: PASS.

- [ ] **Step 5: Commit the detection core**

```bash
git add app/src/main/java/com/navis/bkacs/runtime app/src/main/java/com/navis/bkacs/asr/catalog app/src/main/java/com/navis/bkacs/postprocess/catalog
git commit -m "feat: add runtime target detection and default lane policy"
```

## Task 3: Wire The App To Use The Detected Lane And Stop Crashing On Wrong Packages

**Files:**

- Create: `BKMeeting/app/src/main/java/com/navis/bkacs/runtime/OrtRuntimeAvailabilityChecker.java`
- Create: `BKMeeting/app/src/test/java/com/navis/bkacs/runtime/OrtRuntimeAvailabilityCheckerTest.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/ui/AsrViewModel.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/ui/AsrUiState.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/MainActivity.java`
- Modify: `BKMeeting/app/src/main/res/layout/activity_main.xml`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/asr/pipeline/StreamingAsrOrchestrator.java`
- Modify: `BKMeeting/app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`

- [ ] **Step 1: Write the failing runtime-availability checker test**

```java
@Test
public void missingOrtJni_isReportedNotThrown() {
    OrtRuntimeAvailability availability = checker.check(failingLoader);
    Assert.assertFalse(availability.available);
    Assert.assertTrue(availability.reason.contains("libonnxruntime4j_jni"));
}
```

- [ ] **Step 2: Implement an ORT availability probe before model initialization**

The checker must catch:

```java
UnsatisfiedLinkError
NoClassDefFoundError
ExceptionInInitializerError
```

and convert them into a structured availability result rather than allowing a process crash.

- [ ] **Step 3: Make `AsrViewModel` initialize from the lane decision instead of `options.get(0)`**

The initial selection should come from:

```java
RuntimeLaneDecision decision = DefaultLaneSelector.select(detector.detect(...));
selectedAsrModel = AsrModelCatalog.require(decision.asrModelName);
selectedPunctuationModel = PunctuationModelCatalog.requireNamespace(decision.punctuationNamespace);
```

Also surface a compact status line such as:

```text
Detected target: emulator translated arm64 -> CPU baseline
```

- [ ] **Step 4: Make runtime bootstrap fail loud but not fatal**

Expected behavior on wrong package:

- emit a readable UI error
- keep the app alive
- log the detector result and ORT availability reason

Run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*OrtRuntimeAvailabilityCheckerTest" --tests "*AsrViewModel*" --no-daemon
```

Expected: PASS for the new availability and default-selection paths.

- [ ] **Step 5: Commit the app wiring**

```bash
git add app/src/main/java/com/navis/bkacs/runtime app/src/main/java/com/navis/bkacs/asr/ui app/src/main/java/com/navis/bkacs/MainActivity.java app/src/main/res/layout/activity_main.xml app/src/main/java/com/navis/bkacs/asr/pipeline app/src/main/java/com/navis/bkacs/postprocess/runtime app/src/test/java/com/navis/bkacs/runtime
git commit -m "feat: auto-select runtime lanes and guard ORT bootstrap"
```

## Task 4: Split Packaging Into `cpuCompat` And `qnnArm64`

**Files:**

- Modify: `BKMeeting/app/build.gradle.kts`
- Modify: `BKMeeting/app/libs/README.md`
- Modify: `BKMeeting/app/src/main/jniLibs/README.md`

- [ ] **Step 1: Add failing build-surface expectations to the docs/comments**

Lock the intended matrix:

```text
cpuCompatDebug:
  ABI: x86_64 + arm64-v8a
  ORT: Maven CPU-safe runtime
  QNN libs: not required

qnnArm64Debug:
  ABI: arm64-v8a
  ORT: custom QNN-enabled AAR
  QNN libs: required
```

- [ ] **Step 2: Implement product flavors or an equivalent explicit packaging split**

Preferred flavor names:

```kotlin
productFlavors {
    create("cpuCompat") { dimension = "runtimeSurface" }
    create("qnnArm64") { dimension = "runtimeSurface" }
}
```

Use them to ensure:

- `cpuCompat` does not resolve `app/libs/onnxruntime*.aar`
- `qnnArm64` does resolve the custom AAR and arm64 QNN native libs

- [ ] **Step 3: Lock ABI filters per surface**

Expected:

```text
cpuCompat -> x86_64 and arm64-v8a
qnnArm64 -> arm64-v8a only
```

This is the packaging answer to the current crash: emulator should never install an arm64-only ORT JNI surface again.

- [ ] **Step 4: Build both surfaces**

Run:

```powershell
.\gradlew.bat :app:assembleCpuCompatDebug --no-daemon
.\gradlew.bat :app:assembleQnnArm64Debug --no-daemon
.\gradlew.bat :app:assembleCpuCompatDebugAndroidTest --no-daemon
.\gradlew.bat :app:assembleQnnArm64DebugAndroidTest --no-daemon
```

Expected: PASS for all four tasks.

- [ ] **Step 5: Commit the packaging split**

```bash
git add app/build.gradle.kts app/libs/README.md app/src/main/jniLibs/README.md
git commit -m "build: split cpu-compatible and qnn-arm64 runtime surfaces"
```

## Task 5: Add Verification For Emulator CPU Lane And Preserve QNN Validation Lane

**Files:**

- Create: `BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/CpuCompatLaneSmokeTest.java`
- Modify if needed: `BKMeeting/app/src/androidTest/java/com/navis/bkacs/runtime/QnnInstrumentationTestSupport.java`
- Modify: `BKMeeting/docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md`

- [ ] **Step 1: Write an emulator CPU smoke test**

The test should assert:

```java
RuntimeLaneDecision decision = detector.detect(...);
Assert.assertEquals(RuntimeTargetProfile.EMULATOR_TRANSLATED_ARM64, decision.targetProfile);
Assert.assertEquals("zipformer/fp32", decision.asrModelName);
Assert.assertEquals(ExecutionMode.CPU_ONLY, decision.runtime.executionMode);
```

- [ ] **Step 2: Add a sample-run smoke assertion**

On `cpuCompatDebug`, the app should:

- initialize without `MODEL_LOAD_FAILED`
- avoid `UnsatisfiedLinkError`
- run `Test Sample` to a non-empty or at least non-crashing result path

- [ ] **Step 3: Reconfirm the QNN validation lane still has a clean owner**

Keep `qnnArm64` wired to the existing QNN strict/instrumentation support.

Run:

```powershell
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
```

Expected on local emulator: PASS for the CPU smoke path.

Document that strict QNN tests remain bound to `qnnArm64` device sessions, not emulator.

- [ ] **Step 4: Run the core regression suite**

Run:

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
```

Expected:

- unit tests PASS
- QNN runtime package verification still PASS for the `qnnArm64` surface

- [ ] **Step 5: Commit verification updates**

```bash
git add app/src/androidTest/java/com/navis/bkacs/runtime docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md
git commit -m "test: verify cpu-compatible lane and preserve qnn validation surface"
```

## Task 6: Update The Maintained Docs And Operator Commands

**Files:**

- Modify: `BKMeeting/README.md`
- Modify: `BKMeeting/docs/qnn/playbook.md`

- [ ] **Step 1: Document the supported matrix**

Add a compact table covering:

```text
Target | Package surface | Default ASR | Default punctuation | Runtime mode
```

- [ ] **Step 2: Document the translated-arm64 emulator rule explicitly**

Record the current observed property pattern:

```text
ro.product.cpu.abi = x86_64
ro.product.cpu.abilist = x86_64,arm64-v8a
ro.kernel.qemu = 1
```

and the resulting classification:

```text
emulator CPU lane, not QNN lane
```

- [ ] **Step 3: Document the new commands**

Add at least:

```powershell
.\gradlew.bat :app:assembleCpuCompatDebug --no-daemon
.\gradlew.bat :app:assembleQnnArm64Debug --no-daemon
.\gradlew.bat :app:connectedCpuCompatDebugAndroidTest --no-daemon
```

- [ ] **Step 4: Run a docs sanity pass**

Run:

```powershell
rg -n "assembleDebug|bundleDebug|cpuCompat|qnnArm64|translated arm64|emulator CPU lane" README.md docs
```

Expected: active docs describe the new dual-target packaging and lane-selection rules consistently.

- [ ] **Step 5: Commit the docs**

```bash
git add README.md docs/qnn/playbook.md
git commit -m "docs: describe dual-target lane detection and packaging"
```

## Final Verification Checklist

- [ ] `cpuCompatDebug` installs and opens on emulator without ORT JNI crash
- [ ] emulator detection classifies `x86_64,arm64-v8a` plus `qemu=1` as CPU lane
- [ ] emulator default models are `zipformer/fp32` and `vpcd_balanced`
- [ ] `qnnArm64Debug` still builds with the custom QNN AAR and native libraries
- [ ] arm64 default models are the AI Hub precompiled lanes
- [ ] the app logs or displays the selected lane and the reason
- [ ] wrong-package states fail gracefully instead of surfacing only `Model not ready` or crashing

