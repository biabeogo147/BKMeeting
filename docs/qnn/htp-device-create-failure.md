# QNN HTP Device Creation Failure (`14001`)

This document explains the current hosted-device blocker for BKMeeting's QNN HTP validation:

```text
QNN SetupBackend failed Failed to create device. Error: 14001
```

In QAIRT headers, `14001` maps to:

```text
QNN_DEVICE_ERROR_INVALID_CONFIG
```

Use this document when:

- the app builds and installs correctly
- the custom ORT AAR exposes `addQnn(Map<String, String>)`
- QNN native libraries are present
- strict device validation still fails before real HTP execution is proven

For the maintained end-to-end runbook, use `docs/qnn/playbook.md`.
For dated execution history, use `docs/qnn/validation-log.md`.

## Current symptom

The current failure signature on the hosted Snapdragon device is:

```text
LoadBackend succeed
InitializeBackend succeed
QNN SetupBackend failed Failed to create device. Error: 14001
ORT_FAIL
This session contains graph nodes that are assigned to the default CPU EP,
but fallback to CPU EP has been explicitly disabled by the user.
```

Important detail:

- the final `ORT_FAIL` is downstream
- the earlier `Failed to create device. Error: 14001` is the stronger signal

Do not treat this as a pure graph-coverage failure until `QnnDevice_create(...)` succeeds.

## What is already proven

- [x] the app can be built and installed on the hosted Snapdragon device
- [x] the custom ORT runtime package is detected and usable
- [x] `OrtSession.SessionOptions.addQnn(Map<String, String>)` is present
- [x] `backend_path` is provided for `QNN_HTP` and `QNN_CPU`
- [x] ORT reaches QNN backend loading
- [x] `LoadBackend succeed`
- [x] `InitializeBackend succeed`
- [x] `QnnDevice_getPlatformInfo(...)` succeeds in a direct QAIRT probe
- [x] AUTO mode now reports CPU fallback truthfully when strict QNN probe fails
- [ ] `QnnDevice_create(...)` succeeds on the hosted device
- [ ] strict ASR HTP validation succeeds
- [ ] strict VPCD HTP validation succeeds

## What is already ruled out

These are not the primary blocker anymore:

- missing `addQnn(Map<String, String>)`
- missing `backend_path`
- app-only session wiring bugs inside BKMeeting
- model graph partitioning as the first failure point

Why:

- the same `14001` failure reproduces outside ORT using the direct QAIRT probe in `tools/qnn/qnn_htp_probe.cpp`
- that means the blocker exists below BKMeeting app logic

## Strongest evidence

BKMeeting now has a direct QAIRT probe:

- `tools/qnn/qnn_htp_probe.cpp`

This probe does not use ORT. It loads `libQnnHtp.so`, calls:

- `QnnInterface_getProviders(...)`
- `QnnDevice_getPlatformInfo(...)`
- `QnnDevice_create(...)`

Observed on the hosted Snapdragon device:

```text
backendBuildId=v2.46.0.260424121129
deviceGetPlatformInfo => QNN_SUCCESS
socModel=36
arch=69
signedPdSupport=true
dlbcSupport=true
vtcmSizeMb=8
deviceCreate(platformInfo) => 14001
deviceCreate(null) => 14001
deviceCreate(soc) => 14001
deviceCreate(arch) => 14001
deviceCreate(soc+arch) => 14001
deviceCreate(signedPd=false) => 14001
deviceCreate(signedPd=true) => 14001
```

Interpretation:

- the QAIRT userspace can see the HTP device
- the hosted device reports valid platform information
- HTP device creation still rejects every tested configuration
- the root issue is not currently attributable to BKMeeting's ORT session manager logic

## Cause checklist

Use this checklist in order. The first two causes are the most likely based on current evidence.

### 1. Hosted-device image or policy does not allow the requested HTP device-creation path

- [ ] Check whether the same QAIRT probe succeeds on another QDC image or another physical device

Why this is plausible:

- `QnnDevice_getPlatformInfo(...)` succeeds, so the backend can see hardware metadata
- `QnnDevice_create(...)` still fails for null config and basic HTP configs
- the failure reproduces outside ORT

What would support this cause:

- the same staged runtime package works on a different Snapdragon device or image
- the same hosted image fails regardless of whether ORT or direct QAIRT probe is used

How to test:

1. run `tools/qnn/qnn_htp_probe.cpp` on a second hosted image or device
2. compare the result of `deviceCreate(null)`
3. compare `ro.build.fingerprint`, `ro.board.platform`, and QAIRT build ID

Concrete resolution:

- use a QDC image confirmed to support app-level HTP QAIRT device creation
- or switch validation to a local development kit / retail device where the probe succeeds
- if QDC support is required, raise the exact probe output to Qualcomm/QDC support

### 2. QAIRT userspace libraries staged into the app are not compatible with the hosted device image

- [ ] Compare the currently staged `.so` files against a clean QPM3-extracted package

Why this is plausible:

- app-level runtime uses staged userspace libraries from QAIRT
- device image provides the lower HTP/RPC stack
- a userspace/firmware mismatch can fail at device creation even when library loading succeeds

What would support this cause:

- a different QAIRT version makes `QnnDevice_create(...)` succeed
- a verbatim QPM3-extracted runtime package behaves differently from the current staged inventory

How to test:

1. obtain the target QAIRT package through Qualcomm Package Manager 3
2. extract it cleanly
3. compare file inventory and SHA256 against `app/src/main/jniLibs/arm64-v8a/`
4. rerun the direct probe with:
   - current staged package
   - verbatim QPM3-extracted package
   - one older/newer QAIRT package if available

Concrete resolution:

- stage the QAIRT runtime from a verbatim QPM3 extraction, not from a hand-picked subset
- if needed, move to a QAIRT version known to match the target image

### 3. Manual `jniLibs` staging omitted or altered a required companion library

- [ ] Verify that the staged runtime inventory matches the package Qualcomm intended to ship

Why this is possible:

- BKMeeting currently stages `.so` files manually into `app/src/main/jniLibs/arm64-v8a/`
- manual staging can miss a companion binary or stage an incompatible variant

Why this is not the top suspect:

- backend loading already succeeds
- `QnnDevice_getPlatformInfo(...)` already succeeds
- `/vendor/lib64/libcdsprpc.so` exists on the hosted device
- `vendor.cdsprpcd` is running

What would support this cause:

- file inventory mismatch versus QPM3 extract
- checksum mismatch on files with the same name
- the direct probe starts succeeding after restaging the exact runtime package

How to test:

1. list every `.so` in the staged `jniLibs` directory
2. list every Android runtime `.so` from the QPM3-extracted QAIRT package
3. compare names, count, and SHA256
4. restage from the package without hand-pruning

Concrete resolution:

- restage the Android runtime libraries from the QPM3 package verbatim
- update the staging script so it copies the exact supported inventory

### 4. ORT provider options are invalid for this hosted device

- [ ] Keep this as a secondary hypothesis only after direct QAIRT probe is understood

Why this is possible:

- ORT passes provider options such as:
  - `backend_path`
  - `htp_performance_mode`
  - `soc_model`
  - `htp_arch`
  - `device_id`

Why this is not the current primary cause:

- the direct QAIRT probe reproduces `14001` without ORT
- the probe fails even for `deviceCreate(null)`

What would support this cause:

- direct probe succeeds, but ORT strict session creation still fails
- changing only ORT provider options changes the result while the probe remains healthy

Concrete resolution:

- simplify provider options to the minimum set
- compare ORT's option set against the exact mode that succeeds in a lower-level probe

### 5. Model graph compatibility or provider partitioning

- [ ] Do not investigate this first

Why this is not the first blocker:

- graph work happens after device creation
- current failure occurs at `QnnDevice_create(...)`

When it becomes relevant:

- only after the direct QAIRT probe can create an HTP device successfully
- only after ORT can get past backend setup without `14001`

Concrete resolution:

- resume strict ASR and VPCD investigation only after device creation succeeds

## QPM3 hypothesis: what is true and what is not

This question comes up often, so here is the short answer.

### What is true

QPM3 matters because it is Qualcomm's supported distribution path for:

- QAIRT / QNN SDK packages
- host tools
- companion package contents

Using a QPM3-extracted package reduces the chance that BKMeeting stages the wrong subset of runtime files.

### What is not true

QPM3 is not a runtime service that the Android app itself must call in order for `libQnnHtp.so` to work.

If the correct userspace libraries are staged, the app can load them without QPM3 being present on the device.

### Practical conclusion

- **Yes**, a hand-staged `jniLibs` set can be wrong or incomplete
- **No**, the failure is not because the app skipped a mandatory "QPM3 runtime" step
- **Most likely**, if QPM3 matters here, it matters because the package contents or version alignment are different

## Recommended resolution order

1. rerun the direct QAIRT probe on a second device or image
2. compare the current staged runtime package against a verbatim QPM3 extraction
3. test one alternate QAIRT version if available
4. only after `QnnDevice_create(...)` succeeds, return to ORT strict validation
5. only after strict ORT validation reaches real HTP ownership, return to graph-coverage work

## Minimal decision tree

### If the direct probe fails with `14001` everywhere

Most likely:

- wrong QAIRT package
- incomplete runtime package
- broad compatibility problem

Next action:

- restage from QPM3 and try a different QAIRT version

### If the direct probe fails only on this QDC image

Most likely:

- hosted-device policy or image limitation
- image/userspace mismatch

Next action:

- switch device/image
- escalate the probe output to QDC support

### If the direct probe succeeds but ORT still fails

Most likely:

- ORT provider-option issue
- ORT-specific configuration mismatch

Next action:

- reduce provider options to the minimum working set
- compare ORT behavior against the successful probe setup

## Related files

- `tools/qnn/qnn_htp_probe.cpp`
- `docs/qnn/playbook.md`
- `docs/qnn/validation-log.md`
- `docs/plans/active/2026-05-10-qnn-runtime-package-device-validation.md`
