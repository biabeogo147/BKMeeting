# Phase 7 Lane Matrix

This file freezes the Phase 7 lane table and the evidence surface for each lane.

## Evidence Surfaces

- `Host-side golden gate`
  - runs on CPU-loadable source bundles under `python-model-test/build/...`
  - enforces exact-match, normalized-CER, and critical-regression rules
- `Compiled artifact evidence`
  - reads the shipping `precompiled_qnn_onnx` bundle under `BKMeeting/modelassets/...`
  - cites AI Hub `prepared-artifact`, `compile-run`, `live-run`, and `hybrid-run` records

Shipping `precompiled_qnn_onnx` bundles contain `QNNContext` artifacts, so they are not valid host-side CPU golden targets.

## Track A: VPCD

| Lane | Host-side golden root | Compiled evidence root | Recipe intent | Risk | Order | Status |
| --- | --- | --- | --- | --- | --- | --- |
| `VPCD-L0-control` | `python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128` | `BKMeeting/modelassets/.../vpcd/precompiled_qnn_onnx` + `vpcd_option1_local_aimet/*` | control parity for current punctuation lane | low | 1 | control complete |
| `VPCD-L1-parity-matmul-only` | `python-model-test/build/quantize/vpcd/local_aimet/wint8_aint16_min_max_local_quality_parity/...` | AI Hub compile/live records for same lane | approved matmul-only parity candidate | low | 2 | golden pass; mapped to shipping lane |
| `VPCD-L2-decoder-expanded` | emitted decoder-expanded source bundle | AI Hub compile/live records for same lane | deeper decoder projection coverage | medium | 3 | golden pass; compile pass; live-run pass; current frontrunner |
| `VPCD-L3-broader-attention-ffn` | `python-model-test/build/phase7/candidates/vpcd-l3-broader-attention-ffn` | not pursued after host gate failure | wider decoder attention + FFN quantization | high | 4 | rejected; golden fail (`exact_match_rate=0.0`, `normalized_cer=7.161538`, `critical_regression_count=5`) |
| `VPCD-L4-aggressive-int8` | `python-model-test/build/phase7/candidates/vpcd-l4-aggressive-int8` | not pursued after host gate failure | upper-bound speed probe | very high | 5 | rejected; golden fail (`exact_match_rate=0.0`, `normalized_cer=9.753846`, `critical_regression_count=5`) |

## Track B: Zipformer

| Lane | Host-side golden root | Compiled evidence root | Recipe intent | Risk | Order | Status |
| --- | --- | --- | --- | --- | --- | --- |
| `ZIP-L0-control` | `python-model-test/build/model_bundle/zipformer/fp32` | `BKMeeting/modelassets/.../zipformer/precompiled_qnn_onnx` + `zipformer_encoder_option1/*` | exact transcript control for host-side golden | low | 1 | control complete |
| `ZIP-L1-decoder-qnn` | `python-model-test/build/phase7/candidates/zip-l1-decoder-qnn` | `zipformer_decoder_option1/*` records + `zip-l1-decoder-qnn-compiled-metadata.json` | move `decoder` toward QNN while keeping joiner CPU | medium | 2 | golden pass; decoder compile pass; decoder live-run pass |
| `ZIP-L2-decoder-joiner-qnn` | `python-model-test/build/phase7/candidates/zip-l2-decoder-joiner-qnn` | decoder evidence reused from `ZIP-L1` + `zipformer_joiner_option1/*` records + `zip-l2-decoder-joiner-qnn-compiled-metadata.json` | move both `decoder` and `joiner` toward QNN | high | 3 | golden pass; decoder evidence inherited from `L1`; joiner compile pass; joiner live-run pass; current frontrunner |
| `ZIP-L3-all-three-cohesive` | attempted `python-model-test/build/phase7/candidates/zip-l3-all-three-cohesive` | not pursued after prior qnn_u16u8 evaluation failure | optional cohesive recipe family | very high | 4 | rejected; existing all-three quantized evaluation mismatch on `sample-2`, and host replay is blocked by ONNX external-data layout |

## Golden Rules

- A lane only survives if it passes the host-side golden gate first.
- A surviving host-side lane still cannot enter app benchmarks until it has been uploaded to AI Hub and compiled.
- A compiled lane still cannot be promoted to shipping until Snapdragon validation later confirms the same winner.

## Current Winner Set

- `VPCD`: `VPCD-L2-decoder-expanded`
  - first lane that materially expands decoder-side quantized coverage beyond shipping parity
  - still stays golden-clean and already has compile + live evidence
- `Zipformer`: `ZIP-L2-decoder-joiner-qnn`
  - preserves transcript parity on host-side golden
  - extends QNN candidacy farther than `ZIP-L1`
  - already has compile/live evidence for both offloaded components when combined with the surviving `ZIP-L1` decoder records

Fallback set if later Android integration prefers the lowest-risk option:

- `VPCD`: `VPCD-L1-parity-matmul-only`
- `Zipformer`: `ZIP-L1-decoder-qnn`
