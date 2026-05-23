# Qualcomm-Official Pipeline Options For Android NPU Deployment

This document lists the most viable Qualcomm-aligned paths for taking a model from training/export into Android NPU deployment.

It is intentionally not limited to the current `BKMeeting` implementation.
The goal is to show the official lanes first, then explain which lane best fits this repo.

Use this file when you want to decide **which official pipeline to follow**.
Use `docs/qnn/playbook.md` when you want the repo's current end-to-end execution runbook.
Use `docs/qnn/android-qnn-official-migration.md` when you want the migration story and the runtime contract behind the current repo lane.

## Executive summary

The three strongest options are:

1. **AI Hub Workbench -> `precompiled_qnn_onnx` -> ONNX Runtime on Android**
   - best fit if you want to keep an ONNX Runtime-based app
   - most Qualcomm-aligned path that still preserves BKMeeting's ORT integration style

2. **QPM3 / QAIRT locally -> custom ORT Android build with QNN EP -> QDQ ONNX on Android**
   - best fit if you need local control, repeatable in-repo builds, and minimal dependence on Qualcomm cloud services
   - closest to the current BKMeeting branch

3. **AI Hub Workbench -> QNN-native artifact (`qnn_lib_aarch64_android` or `qnn_context_binary`) -> direct QAIRT / AI Engine Direct integration**
   - best fit if you want the deployment path to look as Qualcomm-native as possible
   - biggest runtime integration change for BKMeeting

## The official sources behind these options

### Qualcomm AI Hub / Workbench

- Overview: [Qualcomm AI Hub Workbench](https://app.aihub.qualcomm.com/docs/index.html)
- Quantization examples: [Quantizing Models](https://app.aihub.qualcomm.com/docs/hub/quantize_examples.html)
- Compile examples: [Compiling Models](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)
- Deployment: [Deploying To Devices](https://app.aihub.qualcomm.com/docs/hub/deployment.html)

### Qualcomm package and SDK distribution

- QPM3 desktop app getting started: [Using Qualcomm Package Manager 3 Desktop App](https://qpm.qualcomm.com/assets/userguide/external/book/2.GettingStarted/2.UsingDesktopApp/UsingDesktopApp.html)
- QPM3 software download flow: [Download Software Packages](https://qpm.qualcomm.com/assets/userguide/external/book/3.Software/2.SoftwareSource/2.Download/Download.html)

### ONNX Runtime official docs for the ORT-based lanes

- Build ORT for Android: [Build for Android](https://onnxruntime.ai/docs/build/android.html)
- QNN Execution Provider: [QNN Execution Provider](https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html)

## Quick decision matrix

| Option | Best when | Keeps ORT app architecture? | Qualcomm cloud dependency | Device-specific compile artifact? | BKMeeting fit |
| --- | --- | --- | --- | --- | --- |
| `precompiled_qnn_onnx` via AI Hub | You want a Qualcomm-supported compile/profiling lane but still want ORT in the app | Yes | Yes | Yes | Very strong |
| Local QAIRT + custom ORT QNN EP | You need local reproducibility and repo-controlled packaging | Yes | No | Optional | Very strong |
| QNN-native artifact via AI Hub | You want the runtime lane closest to Qualcomm-native deployment | No, usually requires deeper runtime change | Yes | Often yes | Strategic alternative |

## Option 1: AI Hub Workbench -> `precompiled_qnn_onnx` -> ONNX Runtime on Android

### Why this option is strong

This is the cleanest Qualcomm-aligned path if you want to **keep ONNX Runtime in the Android app**.

The key reason is in Qualcomm's compile docs: AI Hub supports `precompiled_qnn_onnx`, described as an **ONNX Runtime compatible** output that contains a precompiled QNN binary for Snapdragon devices.

Primary sources:

- [Compiling Models](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)
- [Deploying To Devices](https://app.aihub.qualcomm.com/docs/hub/deployment.html)

### End state

- model preparation and compile happen in Qualcomm's official Workbench lane
- the Android app still uses ONNX Runtime
- QNN graph compilation is moved upstream instead of being discovered for the first time on the device

### Step-by-step

#### Step 1. Start from a supported source model

What to do:

- prepare a source model in one of the formats AI Hub accepts, such as PyTorch, ONNX, or TensorFlow Lite
- choose the target Snapdragon device family early

Why this step exists:

- AI Hub expects a trained source model and a target runtime/device before it can optimize, compile, and validate
- the target device matters because some Qualcomm outputs are device- or SoC-specific

Official sources:

- [AI Hub overview](https://app.aihub.qualcomm.com/docs/index.html)
- [Compiling Models](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)

#### Step 2. Quantize the model using calibration data

What to do:

- run AI Hub quantization with representative calibration data
- prefer the quantized lane for models intended for HTP/NPU execution

Why this step exists:

- Qualcomm's quantization docs explicitly tie this step to on-device performance and HTP efficiency
- many QNN/HTP-friendly flows work best once the model is quantized and calibrated

Official source:

- [Quantizing Models](https://app.aihub.qualcomm.com/docs/hub/quantize_examples.html)

#### Step 3. Compile to `precompiled_qnn_onnx`

What to do:

- use AI Hub compile with target runtime `precompiled_qnn_onnx`
- pin the target device and the QAIRT version if your workflow requires version control

Why this step exists:

- this turns the model into an ONNX Runtime-compatible deployable artifact with QNN compilation already baked in
- it reduces the amount of graph compilation uncertainty left for the device session

Official source:

- [Compiling Models](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)

#### Step 4. Run profile and inference in AI Hub before touching the app

What to do:

- use AI Hub profile and inference jobs on the intended Snapdragon target
- confirm correctness and performance before app integration

Why this step exists:

- Qualcomm's own workflow is: optimize, infer, then deploy
- this narrows failures earlier and prevents app integration from becoming the first place where model/runtime issues appear

Official sources:

- [AI Hub overview](https://app.aihub.qualcomm.com/docs/index.html)
- [Deploying To Devices](https://app.aihub.qualcomm.com/docs/hub/deployment.html)

#### Step 5. Download the deployable `precompiled_qnn_onnx` artifact

What to do:

- download the deployable output produced by AI Hub
- record the exact device target and QAIRT version used during compile

Why this step exists:

- the compiled artifact is now part of your release input
- device specificity and runtime-version specificity need to be tracked, not guessed later

Official source:

- [Deploying To Devices](https://app.aihub.qualcomm.com/docs/hub/deployment.html)

#### Step 6. Integrate the artifact into the Android app using ONNX Runtime + QNN runtime packaging

What to do:

- package the compiled ONNX artifact into the app's model asset flow
- package the Android runtime side required by ORT + QNN

Why this step exists:

- `precompiled_qnn_onnx` still assumes an ONNX Runtime execution environment on device
- compile-time success in AI Hub does not remove the need for correct app-side runtime packaging

Official sources:

- [Build for Android](https://onnxruntime.ai/docs/build/android.html)
- [QNN Execution Provider](https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html)

### Why this lane is likely the best Qualcomm-aligned fit for BKMeeting

- it preserves the app's ONNX Runtime architecture
- it makes model compilation more official and less improvised
- it gives stronger Qualcomm-native evidence before Android integration starts

### Main trade-off

- this lane depends on Qualcomm cloud tooling and its supported model flow
- you trade some local control for a more official upstream compile/profiling story

## Option 2: QPM3 / QAIRT locally -> custom ORT Android build with QNN EP -> QDQ ONNX on Android

### Why this option is strong

This is the strongest option when you want the whole build and packaging process to be **local, repeatable, and under repo control**.

It is also the closest official lane to what BKMeeting has already been doing, but with a stricter requirement:

- SDKs should come from **QPM3 / QAIRT official packaging**
- ORT build and provider options should stay aligned to official ORT QNN docs

Primary sources:

- [Using Qualcomm Package Manager 3 Desktop App](https://qpm.qualcomm.com/assets/userguide/external/book/2.GettingStarted/2.UsingDesktopApp/UsingDesktopApp.html)
- [Download Software Packages](https://qpm.qualcomm.com/assets/userguide/external/book/3.Software/2.SoftwareSource/2.Download/Download.html)
- [Build for Android](https://onnxruntime.ai/docs/build/android.html)
- [QNN Execution Provider](https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html)

### End state

- QAIRT is installed locally from Qualcomm's official package path
- ORT is built locally with QNN EP enabled
- the Android app packages the resulting runtime and model assets itself

### Step-by-step

#### Step 1. Install QPM3 and obtain QAIRT through the official package flow

What to do:

- install Qualcomm Package Manager 3
- download and extract the required QAIRT package from the official package manager flow

Why this step exists:

- this is Qualcomm's supported SDK distribution path
- it reduces the chance that runtime files are hand-picked incorrectly from an unofficial or partial install

Official sources:

- [Using Qualcomm Package Manager 3 Desktop App](https://qpm.qualcomm.com/assets/userguide/external/book/2.GettingStarted/2.UsingDesktopApp/UsingDesktopApp.html)
- [Download Software Packages](https://qpm.qualcomm.com/assets/userguide/external/book/3.Software/2.SoftwareSource/2.Download/Download.html)

#### Step 2. Prepare a quantized ONNX model for QNN/HTP use

What to do:

- create or verify a quantized ONNX model with representative calibration data
- keep model export, quantization, and validation outside the Android app build itself

Why this step exists:

- Qualcomm's quantization flow exists because on-device acceleration usually depends on calibrated, reduced-precision models
- mixing model preparation with APK packaging makes failures hard to isolate

Official source:

- [Quantizing Models](https://app.aihub.qualcomm.com/docs/hub/quantize_examples.html)

#### Step 3. Build ONNX Runtime for Android with QNN EP enabled

What to do:

- build ORT for Android
- enable QNN EP
- point ORT at the QAIRT SDK with `--qnn_home`

Why this step exists:

- the stock CPU-only Android package is not enough for QNN execution
- this step creates the ORT runtime shell that can register and use the QNN provider

Official sources:

- [Build for Android](https://onnxruntime.ai/docs/build/android.html)
- [QNN Execution Provider](https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html)

#### Step 4. Package the official QAIRT runtime libraries into the Android app

What to do:

- package the Android runtime libraries that correspond to the QAIRT SDK you built against
- avoid inventing a private subset unless you have verified that the subset exactly matches the official runtime needs

Why this step exists:

- QNN EP registration in ORT does not replace the need for Qualcomm runtime libraries
- version mismatch between SDK userspace and device/runtime expectations is a real failure class

Official basis:

- QAIRT package delivery through QPM3: [Download Software Packages](https://qpm.qualcomm.com/assets/userguide/external/book/3.Software/2.SoftwareSource/2.Download/Download.html)
- ORT QNN EP runtime expectations: [QNN Execution Provider](https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html)

#### Step 5. Register QNN provider options exactly as ORT expects

What to do:

- configure provider options according to ORT's QNN EP docs
- treat options like `backend_path`, `backend_type`, profiling, and context-cache controls as contract, not guesswork

Why this step exists:

- ORT's QNN provider behavior is option-driven
- several hard-to-debug failures come from invalid or incomplete provider options

Official source:

- [QNN Execution Provider](https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html)

#### Step 6. Validate locally, then on real Snapdragon hardware

What to do:

- verify that the app builds and can create sessions locally
- run strict validation on a real Snapdragon device only after local packaging gates pass

Why this step exists:

- local build checks catch packaging and Java-surface mistakes cheaply
- only a real Snapdragon device can prove actual HTP device creation and execution

Official basis:

- ORT Android deployment/build expectations: [Build for Android](https://onnxruntime.ai/docs/build/android.html)
- Qualcomm deployment guidance: [Deploying To Devices](https://app.aihub.qualcomm.com/docs/hub/deployment.html)

### Why this lane is likely the best fit when BKMeeting needs maximum control

- it is fully scriptable in the repo
- it supports private model flows and private calibration data
- it does not depend on AI Hub availability for every iteration

### Main trade-off

- this is the easiest lane to get subtly wrong if the team drifts away from official package contents or provider-option docs
- you own more of the integration burden

## Option 3: AI Hub Workbench -> QNN-native artifact -> direct QAIRT / AI Engine Direct integration

### Why this option is strong

This is the path to choose if the goal is to look **as Qualcomm-native as possible**, even if that means moving away from the current ORT-centered app runtime.

AI Hub compile docs expose QNN-native outputs such as:

- `qnn_lib_aarch64_android`
- `qnn_context_binary`

Primary source:

- [Compiling Models](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)

### End state

- the model is compiled into a QNN-native deployable artifact
- the Android app integrates through QAIRT / AI Engine Direct rather than using ORT as the main runtime layer

### Step-by-step

#### Step 1. Start in AI Hub with a supported source model

What to do:

- bring the source model into AI Hub
- choose the target Snapdragon class and intended runtime outcome up front

Why this step exists:

- AI Hub compile output depends on the target runtime format
- QNN-native outputs are not interchangeable with ORT outputs

Official sources:

- [AI Hub overview](https://app.aihub.qualcomm.com/docs/index.html)
- [Compiling Models](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)

#### Step 2. Quantize first if the target is HTP/NPU

What to do:

- run quantization with representative data before compile

Why this step exists:

- Qualcomm's on-device optimization story assumes quantization is one of the main levers for HTP/NPU efficiency

Official source:

- [Quantizing Models](https://app.aihub.qualcomm.com/docs/hub/quantize_examples.html)

#### Step 3. Choose the QNN-native output type deliberately

What to do:

- choose `qnn_lib_aarch64_android` if you want an Android-targeted QNN model library
- choose `qnn_context_binary` if you want a more device-specific compiled context

Why this step exists:

- these artifacts make different portability/performance trade-offs
- this decision affects how much runtime flexibility remains on the device

Official source:

- [Compiling Models](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)

#### Step 4. Run profile and inference through AI Hub before app integration

What to do:

- validate correctness and performance on the intended target class before Android integration

Why this step exists:

- Qualcomm's deployment flow assumes you should validate the artifact before shipping it into an app
- this keeps runtime integration from becoming the first debugging surface

Official sources:

- [AI Hub overview](https://app.aihub.qualcomm.com/docs/index.html)
- [Deploying To Devices](https://app.aihub.qualcomm.com/docs/hub/deployment.html)

#### Step 5. Integrate directly with QAIRT / AI Engine Direct on Android

What to do:

- package the runtime and invoke the QNN-native artifact through Qualcomm's runtime stack rather than ORT session creation

Why this step exists:

- this lane only pays off if the app actually uses the QNN-native artifact as intended
- otherwise you carry migration cost without receiving the main benefit

Official source:

- [Deploying To Devices](https://app.aihub.qualcomm.com/docs/hub/deployment.html)

### Why this lane may still be relevant to BKMeeting

- if ORT continues to be a recurring source of friction
- if the team wants a more Qualcomm-native runtime boundary
- if device-specific compiled artifacts are acceptable

### Main trade-off

- this is the largest app-runtime migration
- it is not a small refactor from the current BKMeeting design

## Recommendation for BKMeeting

If the goal is to stay close to Qualcomm's official guidance **without throwing away the current ORT-based app architecture**, the strongest order is:

1. **First choice:** AI Hub Workbench -> `precompiled_qnn_onnx`
2. **Second choice:** local QAIRT + custom ORT Android QNN EP
3. **Strategic alternative:** QNN-native artifact + direct QAIRT integration

Why this recommendation order:

- BKMeeting already has ORT-based Android runtime wiring
- `precompiled_qnn_onnx` is the most official-looking way to keep that architecture
- the local QAIRT + ORT path is still valid, but it requires more discipline around package contents and runtime alignment
- the QNN-native path is real and official, but it is a runtime architecture change, not just a packaging tweak

## What this means for the current branch

The current branch is closest to **Option 2**, but the repo should probably evolve in one of two directions:

- move **upstream** toward **Option 1** for more Qualcomm-owned model compilation and validation
- or move **deeper** into **Option 3** if the team wants a more direct QAIRT-native runtime

Staying halfway between them is where the most ambiguity lives.

## Reference links

- Qualcomm AI Hub Workbench overview:
  - [https://app.aihub.qualcomm.com/docs/index.html](https://app.aihub.qualcomm.com/docs/index.html)
- Qualcomm AI Hub quantization:
  - [https://app.aihub.qualcomm.com/docs/hub/quantize_examples.html](https://app.aihub.qualcomm.com/docs/hub/quantize_examples.html)
- Qualcomm AI Hub compile:
  - [https://app.aihub.qualcomm.com/docs/hub/compile_examples.html](https://app.aihub.qualcomm.com/docs/hub/compile_examples.html)
- Qualcomm AI Hub deployment:
  - [https://app.aihub.qualcomm.com/docs/hub/deployment.html](https://app.aihub.qualcomm.com/docs/hub/deployment.html)
- Qualcomm Package Manager 3 desktop guide:
  - [https://qpm.qualcomm.com/assets/userguide/external/book/2.GettingStarted/2.UsingDesktopApp/UsingDesktopApp.html](https://qpm.qualcomm.com/assets/userguide/external/book/2.GettingStarted/2.UsingDesktopApp/UsingDesktopApp.html)
- Qualcomm Package Manager 3 software download guide:
  - [https://qpm.qualcomm.com/assets/userguide/external/book/3.Software/2.SoftwareSource/2.Download/Download.html](https://qpm.qualcomm.com/assets/userguide/external/book/3.Software/2.SoftwareSource/2.Download/Download.html)
- ONNX Runtime Android build:
  - [https://onnxruntime.ai/docs/build/android.html](https://onnxruntime.ai/docs/build/android.html)
- ONNX Runtime QNN Execution Provider:
  - [https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html](https://onnxruntime.ai/docs/execution-providers/QNN-ExecutionProvider.html)
