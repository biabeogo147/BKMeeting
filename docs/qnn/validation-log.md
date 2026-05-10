# QNN Validation Log

This file records dated QNN runtime checkpoints and blockers.

For the maintained runbook, use `docs/qnn/playbook.md`.

## 2026-05-10: physical-device fallback baseline

Observed on a Qualcomm Device Cloud Snapdragon session:

- SSH tunnel plus ADB remote host access worked
- app APK and `androidTest` APK both installed successfully
- `com.navis.bkacs.asr.runtime.QnnRuntimeFallbackInstrumentationTest` passed
- `com.navis.bkacs.postprocess.runtime.VpcdQnnRuntimeFallbackInstrumentationTest` passed

Strict HTP did not pass yet:

- `com.navis.bkacs.asr.runtime.QnnHtpStrictDeviceTest` failed at the runtime packaging gate
- failure reason: the then-active Maven ORT artifact did not expose `OrtSession.SessionOptions.addQnn(Map<String, String>)`

What this proved:

- the Android runtime scaffolding was already sound on real hardware for CPU and AUTO fallback behavior
- the remaining blocker moved from app logic to runtime packaging

Related implementation note:

- the physical VPCD fallback run also surfaced a real bug in the fixed-shape CPU fallback path
- that bug was fixed in `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`

## 2026-05-11: local runtime package readiness

Local packaging completed after the original cloud session:

- custom ORT AAR built from vendored `third_party/onnxruntime-v1.17.1`
- current ORT commit recorded in the repo: `8f5c79cb63f09ef1302e85081093a3fe4da1bc7d`
- custom Java API surface now exposes:
  - `OrtProvider.QNN`
  - `OrtSession.SessionOptions.addQnn(Map<String, String>)`
- staged AAR:
  - `app/libs/onnxruntime-release.aar`
- staged QAIRT runtime libraries:
  - `app/src/main/jniLibs/arm64-v8a/`

Local readiness checks passed:

```powershell
.\gradlew.bat :app:printQnnRuntimePackageStatus --no-daemon
.\gradlew.bat :app:verifyQnnRuntimePackageInputs --no-daemon
.\gradlew.bat :app:testDebugUnitTest --no-daemon
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleDebugAndroidTest --no-daemon
```

Important caveat:

- staged QAIRT libraries did not explicitly include `libcdsprpc.so`
- if the next strict HTP run fails on backend or RPC bridge loading, inspect device image libraries and logcat before changing app logic

## Current next step

The repo is now ready for the next device rerun.

Open a Snapdragon session, then:

1. verify `adb devices -l` through the QDC tunnel
2. install `app-debug.apk` and `app-debug-androidTest.apk`
3. rerun:
   - `QnnHtpStrictDeviceTest`
   - `VpcdQnnHtpStrictDeviceTest`
4. capture diagnostics and logcat
5. decide whether the next phase is:
   - failure triage
   - benchmark collection
   - production-mode policy
