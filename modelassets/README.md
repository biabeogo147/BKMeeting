# Canonical Model Repository

`modelassets/src/main/assets/model-repository/` là model source duy nhất của BKMeeting. `model-engineering` materialize repository; Android không nghiên cứu hoặc tái tạo quantization.

## Layout

```text
model-repository/
  model-index.json
  manifests/
  artifacts/
    zipformer/
    vpcd/
  fixtures/
    zipformer/
    vpcd/
```

Index khai báo model, configuration, artifact ID, manifest, representation, execution target và build surfaces. Manifest v2 khai báo component role, relative file, SHA-256, precision, shape, provider, provenance và validation.

## Canonical artifacts

- Zipformer FP32 CPU.
- Zipformer compiled AIMET encoder-MatMul QNN HTP; decoder/joiner/tokens CPU.
- VPCD FP32 CPU.
- VPCD compiled AIMET encoder-MatMul QNN HTP; tokenizer/maps/autoregressive loop CPU.

Không còn legacy catalog, namespace, bundle manifest hoặc display-name selection.

## Materialization

Chạy từ `model-engineering/` với package Python đã cài và [payload đầy đủ](../docs/model-engineering/aihub-android-operations.md#materialize-canonical-repository).

```bash
python -m model_engineering android-model-repository \
  --build-root build/android-integration \
  --destination ../modelassets/src/main/assets/model-repository
```

Repository được promote nguyên tử. Model binary và generated repository không được commit.

## Gradle consumption

- `prepareCpuModelRepository`: chọn FP32 artifact cho hai model.
- `prepareQnnDebugModelRepository`: chọn NPU artifact cho hai model.
- `prepareQnnAssetPackRepository`: tạo install-time pack.
- `verifyModelRepository`: kiểm tra exact IDs, retained checksums, relative paths và component bytes.
- Appium package builder chọn hai benchmark representations của một model từ cùng root.

Build phải fail khi index, manifest, role, component hoặc checksum thiếu/sai. Không sửa manifest để che mismatch và không copy riêng ONNX mà bỏ `model.bin` hoặc CPU support.

## Read next

- [Architecture](../docs/architecture.md)
- [Testing](../docs/android/testing.md)
- [Qualcomm NPU operations](../docs/android/qualcomm-npu-operations.md)
