# Native QNN Runtime Libraries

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
