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

## Current staging status

Hai precompiled namespaces hiện là legacy staging inputs, không phải clean-rebuild artifacts mới nhất:

| Bundle | Staged target/checksum | Canonical upstream target/checksum | Trạng thái |
|---|---|---|---|
| Zipformer | `mmd24d33q` / `61cdf620…` | `mqep43d7m` / `8568fdc6…` | khác precision và bytes |
| VPCD | `mnjd5v7xn` / `e3a317b5…` | `mqpyjggoq` / `c2886b67…` | khác compiled target và bytes |

Không dùng staged precompiled directories để báo cáo performance cho current models. Exact upstream fields nằm trong [Bản ghi artifact model quantized hiện tại](../docs/evidence/2026-05-24-model-quantization-and-artifact-refresh.md). Đồng bộ production bytes là deployment change riêng, yêu cầu bảo toàn manifest/fixture và có fresh strict-device evidence.

## Bundle contract

Mỗi bundle cần:

- `bundle_manifest.json` hoặc `artifact-manifest.json` theo resolver contract;
- mọi component file được manifest khai báo;
- checksum khớp bytes;
- fixed-shape/dtype/execution target rõ theo component;
- ASR fixtures `sample_manifest.jsonl` và `expected_outputs.jsonl`, hoặc punctuation `golden_samples.jsonl`;
- `io_contract.json` khi compiled I/O khác source;
- `model.bin` nằm cạnh `EPContext` ONNX khi external data được khai báo.

## Target provider boundaries

- Zipformer canonical precompiled bundle: AIMET INT8/INT16 encoder MatMul chạy QNN HTP; decoder, joiner và tokens chạy CPU.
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
