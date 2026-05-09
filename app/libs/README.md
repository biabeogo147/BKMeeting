# Local Android Runtime Libraries

This folder is reserved for the custom ONNX Runtime Android artifact used by the QNN deploy branch.

Expected deploy-phase contents:

- custom ONNX Runtime Android AAR with QNN EP enabled
- a short inventory of the ONNX Runtime commit/tag and QNN SDK version used to build it

Native Qualcomm/QNN libraries, if they are allowed to ship in the APK, should live under:

```text
app/src/main/jniLibs/arm64-v8a/
```

Do not add large SDK or redistributable binaries until the branch confirms licensing, repository size policy, and the exact runtime artifact names. The Maven `com.microsoft.onnxruntime:onnxruntime-android` dependency remains the CPU-safe path until the custom artifact is wired and verified.
