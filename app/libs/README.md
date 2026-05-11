# Local Android Runtime Libraries

This folder is reserved for the custom ONNX Runtime Android artifact used by the QNN deploy branch.

Expected deploy-phase contents:

- custom ONNX Runtime Android AAR with QNN EP enabled
- a short inventory of the ONNX Runtime commit/tag and QNN SDK version used to build it

Gradle now auto-detects a local custom ORT artifact from `app/libs/onnxruntime*.aar` and falls back to Maven
`com.microsoft.onnxruntime:onnxruntime-android:1.19.2` when no local AAR is present.

Rules for this folder:

- keep at most one custom ORT AAR here at a time
- do not copy the ORT Extensions AAR here; it stays on the Maven dependency path
- record the AAR filename, SHA256, ORT source tag/commit, and QNN SDK version in `docs/qnn/validation-log.md`

Native Qualcomm/QNN libraries, if they are allowed to ship in the APK, should live under:

```text
app/src/main/jniLibs/arm64-v8a/
```

Useful commands:

```powershell
.\tools\qnn\package-ort-android-qnn-aar.ps1 -StageToApp
.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
```

The helper script resolves repo-owned paths relative to the cloned repo and host-owned paths from environment variables such as `ANDROID_SDK_ROOT`, `ANDROID_NDK_ROOT`, and `JAVA_HOME`. If your machine uses a different layout, pass explicit parameters instead of editing the script.

When a custom AAR is present, these Gradle helpers now also inspect the AAR contents to confirm that:

- `classes.jar` exists
- `ai.onnxruntime.OrtSession$SessionOptions` exists
- the Java API surface exposes `addQnn(Map)`

Do not add large SDK or redistributable binaries until the branch confirms licensing, repository size policy, and the exact runtime artifact names. The Maven `com.microsoft.onnxruntime:onnxruntime-android` dependency remains the CPU-safe path until the custom artifact is wired and verified.
