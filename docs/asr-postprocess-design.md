# ASR Post-processing Design

## Muc tieu hien tai
- Tach punctuation thanh domain rieng, khong de logic placeholder nam lan trong ASR runtime.
- Chuan bi san cho model asset-backed `assets/vietnamese-punc-cap-denorm-v1`.
- Chua rang buoc vao ONNX hay heuristic cu.

## Kien truc hien tai

### Package
- `com.navis.bkacs.postprocess.catalog`
  - `PunctuationModelCatalog`
- `com.navis.bkacs.postprocess.runtime`
  - `PunctuationRuntime`
  - `PunctuationProcessor`
  - `AssetBackedPunctuationRuntime`
  - `PassthroughPunctuationProcessor`

### Luong runtime
1. `StreamingInferenceEngine` nhan `tokenIds` tu ASR decoder.
2. Engine goi `PunctuationRuntime.processTokens(...)`.
3. `PunctuationRuntime` chon processor theo `PostProcessConfig.ModelConfig.localPath`.
4. Neu model co dang `assets://...`, runtime se tao `AssetBackedPunctuationRuntime`.
5. Placeholder hien tai chua chay inference punctuation that; no tam thoi tra ve text goc qua `PassthroughPunctuationProcessor`.

## Tich hop UI
- `MainActivity` nap model tu `PunctuationModelCatalog`.
- Khi user doi punctuation model trong spinner, app goi `StreamingAsrOrchestrator.updatePostProcessModel(...)`.
- Vi day la post-process runtime, khong can recreate ASR engine.

## Tich hop ASR
- `StreamingInferenceEngine` van la noi goi post-process.
- ASR model runtime va punctuation runtime da duoc tach ro:
  - ASR dung `AsrModelCatalog`
  - punctuation dung `PunctuationModelCatalog`
  - ha tang copy path ASR dung `com.navis.bkacs.model.runtime.ModelPathResolver`

## Trang thai `vietnamese-punc-cap-denorm-v1`
- Asset da co trong `app/src/main/assets/vietnamese-punc-cap-denorm-v1`.
- Runtime hien tai moi nhan dien duoc `assets://vietnamese-punc-cap-denorm-v1`.
- Chua co buoc copy ca folder asset ra local.
- Chua co inference runner cho `model.safetensors`.

## Huong tiep theo
- Them mot lop chuan bi asset folder cho punctuation model.
- Dinh nghia metadata/descriptor rieng cho punctuation model neu can them file tokenizer, config, weight.
- Khi chon duoc runtime Android phu hop, noi `AssetBackedPunctuationRuntime` vao inference that.
