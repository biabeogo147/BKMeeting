# modelassets

`modelassets/` là install-time asset-pack source cho offline model surface của BKMeeting. Upstream `quantized-viet-asr-model` tạo model bytes, manifest và fixtures; BKMeeting package và kiểm chứng chúng trên Android.

## Delivery contract

- Debug workflows có thể mirror assets vào base APK.
- `qnnOfficialArm64` release được build bằng AAB.
- Maintained offline delivery là AAB → install-time asset split → APKS/device install.
- Single release APK không được hỗ trợ với payload hiện tại.

## Current namespaces

```text
models/asr/zipformer/fp32
models/asr/zipformer/precompiled_qnn_onnx
models/punctuation/vpcd/fp32
models/punctuation/vpcd/vpcd_balanced
models/punctuation/vpcd/precompiled_qnn_onnx
```

Namespace là storage compatibility, không phải backend truth. Đọc component metadata trong manifest.

## Bundle contract

Mỗi bundle cần:

- `bundle_manifest.json` hoặc `artifact-manifest.json` theo resolver contract;
- mọi component file được manifest khai báo;
- checksum khớp bytes;
- fixed-shape/dtype/execution target rõ theo component;
- ASR fixtures `sample_manifest.jsonl` và `expected_outputs.jsonl`, hoặc punctuation `golden_samples.jsonl`;
- `io_contract.json` khi compiled I/O khác source;
- `model.bin` nằm cạnh `EPContext` ONNX khi external data được khai báo.

## Current provider boundaries

- Zipformer precompiled bundle: encoder QNN HTP; decoder, joiner và tokens CPU.
- VPCD precompiled bundle: model QNN HTP; tokenizer, ID maps và autoregressive loop CPU.
- FP32/QDQ control bundles: CPU.

## Sync rule

Materialize bundle ở `<QUANTIZED_MODEL_ROOT>` bằng canonical pipeline, sau đó sync theo manifest v2/checksum. Không dùng script hoặc variant label lịch sử; không copy riêng ONNX mà bỏ external context/fixtures.

Sau sync:

```bash
./gradlew :app:testCpuCompatDebugUnitTest
./gradlew :app:verifyQnnRuntimePackageInputs
```

Nếu artifact/provider contract đổi, physical Snapdragon strict tests là bắt buộc trước promotion.

## Read next

- [Architecture](../docs/architecture.md)
- [Qualcomm NPU operations](../docs/qualcomm-npu-operations.md)
- [Testing](../docs/testing.md)
