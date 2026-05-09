# QNN Device Validation Notes

This document records the preflight state before Android QNN HTP/NPU runtime implementation starts.

## Current Preflight Status

| Area | Status |
| --- | --- |
| Zipformer QNN artifact | Packaged as `models/asr/zipformer/qnn_u16u8` with QDQ quantization metadata and fixed encoder shapes. |
| VPCD QNN artifact | Packaged as `models/punctuation/vpcd/model.mobile.onnx`; byte-identical to Python `vpcd_balanced.onnx`. |
| VPCD manifest | Declares QDQ quantization and QNN-readiness metadata. |
| VPCD fixed-shape candidate | Prepared in `python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128`; Python QNN preflight passed. |
| Android QNN runtime | Not implemented yet; current sessions still use the Maven ONNX Runtime Android CPU path. |
| Physical HTP proof | Not run yet. |

## VPCD Manifest State

`models/punctuation/vpcd/bundle_manifest.json` now declares:

```json
"quantization": {
  "format": "QDQ",
  "activation_type": "quint16",
  "weight_type": "quint8",
  "preset": "sd8g2_balanced",
  "fixed_shapes": false
}
```

It also declares:

```json
"qnn_readiness": {
  "target_backend": "qnn_htp",
  "model_session_candidate": true,
  "tokenizer_policy": "cpu_only_first_slice",
  "requires_fixed_shapes": true,
  "fixed_shapes_ready": false
}
```

`fixed_shapes_ready = false` is intentional for the active Android CPU-safe namespace. The current active VPCD ONNX inputs remain symbolic:

- `input_ids`: `[batch, encoder_sequence]`
- `attention_mask`: `[batch, encoder_sequence]`
- `decoder_input_ids`: `[batch, decoder_sequence]`
- `decoder_attention_mask`: `[batch, decoder_sequence]`

The fixed-shape path has now been prepared in Python as a deploy candidate:

```text
python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128/
  bundle_manifest.json
  model.mobile.onnx
  tokenizer.encode.onnx
  tokenizer.decode.onnx
  tokenizer.to_model_id_map.json
  tokenizer.from_model_id_map.json
  golden_samples.jsonl
  qnn_preflight_report.json
```

Candidate identity:

- model variant: `vpcd_balanced_fixed_1024x128`
- model SHA256: `3A54567924281D472C8B271E0D5FCCB59652DF0C05A7A6D9CC586E17AB9888CA`
- manifest SHA256: `DC4ADE5F18CD9474148B50BC83A27DD5C79962FBF2D31FE1281DCA41E5FBB561`
- QNN preflight report SHA256: `33D8C15FEF86AFA12CE263B8BFE2DAF3276E9A6D7797F669B9E69CA1F7095A70`
- fixed inputs: `input_ids[1,1024]`, `attention_mask[1,1024]`, `decoder_input_ids[1,128]`, `decoder_attention_mask[1,128]`

The Android QNN branch should either copy this candidate into the chosen production namespace or stage it under an explicit VPCD QNN namespace. Keep the current dynamic active bundle as the CPU fallback baseline until that branch makes the namespace decision.

## First Strict Validation Target

When QNN EP runtime packaging is ready:

- ASR: `zipformer/qnn_u16u8`, start with encoder on QNN HTP and decoder/joiner on CPU.
- VPCD: the fixed-shape `qnn_fixed_1024x128/model.mobile.onnx` candidate on QNN HTP.
- VPCD tokenizer graphs: keep `tokenizer.encode.onnx` and `tokenizer.decode.onnx` on CPU through ORT Extensions.
- Strict mode: disable ORT CPU fallback for any QNN-requested session.

Expected diagnostics should make the selected provider explicit:

```text
ASR_RUNTIME requested=QNN_HTP_STRICT selected=QNN_HTP component=encoder
PUNCT_RUNTIME requested=QNN_HTP_STRICT selected=QNN_HTP component=model
PUNCT_RUNTIME tokenizerProvider=CPU reason=first_slice_policy
```
