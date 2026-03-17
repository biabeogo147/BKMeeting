# ASR Unit Test Plan cho BKMeeting

Tai lieu nay cap nhat lai ke hoach test theo codebase hien tai sau refactor package va post-process runtime.

## 1) Hien trang test trong repo

Dang co:
- `app/src/test/java/com/navis/bkacs/asr/model/StreamingInferenceEngineJavaTest.java`
- `app/src/test/java/com/navis/bkacs/asr/model/ModelPathResolverJavaTest.java`
- `app/src/test/java/com/navis/bkacs/asr/vad/SegmentAssemblerJavaTest.java`

## 2) Diem can luu y sau refactor

- `ModelPathResolver` da chuyen sang package `com.navis.bkacs.asr.storage`.
- `ModelCatalog` da doi thanh `AsrModelCatalog`.
- `PunctuationModelCatalog` da chuyen sang `com.navis.bkacs.postprocess.catalog`.
- `TextPostProcessor` da bi loai bo. Punctuation runtime hien tai di qua:
  - `PunctuationRuntime`
  - `PunctuationProcessor`
  - `AssetBackedPunctuationRuntime`
  - `PassthroughPunctuationProcessor`

## 3) Huong test nen bo sung

### A. ASR runtime
- `ModelPathResolverJavaTest`: giu lai va cap nhat import/package moi.
- `StreamingInferenceEngineJavaTest`: cap nhat theo luong tra `DecodedTokensResult`.
- `OnnxSessionManagerTest`: tiep tuc test load 3 session encoder/decoder/joiner.

### B. Post-process runtime
- `PunctuationRuntimeTest`
  - `assetsPath_createsAssetBackedRuntime`
  - `nonAssetsPath_createsPassthroughProcessor`
  - `updateModel_switchesProcessor`
- `AssetBackedPunctuationRuntimeTest`
  - `isAssetModel_trueForAssetsPrefix`
  - `getModelPath_returnsConfiguredPath`
- `PassthroughPunctuationProcessorTest`
  - `process_rawText_passthrough`

### C. UI flow
- Khi doi ASR model trong spinner, `AsrViewModel` phai reconfigure engine.
- Khi doi punctuation model trong spinner, `AsrViewModel` chi push runtime moi vao engine.

## 4) Ghi chu

- Moi truong hien tai chua co Gradle wrapper trong repo, nen can chuan bi cach chay test nhat quan truoc khi dua vao CI.
- Punctuation asset-backed runtime moi la placeholder, vi vay unit test nen assert behavior chon processor, khong assert ket qua punctuate that.
