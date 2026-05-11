# Native QNN Runtime Libraries

For the maintained runtime-packaging flow, see `docs/qnn/playbook.md`.

For the latest validation status and staged-runtime notes, see `docs/qnn/validation-log.md`.

Stage Qualcomm/QNN runtime `.so` files under:

```text
app/src/main/jniLibs/arm64-v8a/
```

Expected validation-time inventory:

- `libonnxruntime.so`
- `libQnnSystem.so`
- `libQnnHtp.so`
- `libQnnHtpPrepare.so`
- versioned `libQnnHtpV*.so`
- any required RPC bridge such as `libcdsprpc.so`

Before copying binaries into the repo, record for each file:

- source path
- SHA256
- redistribution status
- whether the file may be committed or must stay local-only

Use `.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon` to confirm Gradle can see the staged native libraries, and `.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon` to fail fast when the package is incomplete.

Repo-local helper:

```powershell
.\tools\qnn\stage-qairt-runtime.ps1
```

The staging helper resolves the destination directory relative to the cloned repo and resolves the QAIRT root from `QNN_SDK_ROOT`, `QAIRT_ROOT`, or `<ANDROID_SDK_ROOT>/qairt/2.46.0.260424`. Override parameters only when your local SDK layout differs.

Current QAIRT staging note: the SDK inventory used in this repo provided `libQnnSystem.so`, `libQnnHtp.so`, `libQnnHtpPrepare.so`, and versioned `libQnnHtpV*.so`, but did not provide `libcdsprpc.so` explicitly. If strict HTP validation later fails on a missing RPC bridge, inspect device image libraries and logcat before changing BKMeeting runtime code.
