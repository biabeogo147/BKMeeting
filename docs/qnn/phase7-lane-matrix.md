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
| `VPCD-L3-broader-attention-ffn` | emitted broader attention/ffn source bundle | AI Hub compile/live records for same lane | wider decoder attention + FFN quantization | high | 4 | pending |
| `VPCD-L4-aggressive-int8` | emitted aggressive int8 source bundle | AI Hub compile/live records for same lane | upper-bound speed probe | very high | 5 | pending |

## Track B: Zipformer

| Lane | Host-side golden root | Compiled evidence root | Recipe intent | Risk | Order | Status |
| --- | --- | --- | --- | --- | --- | --- |
| `ZIP-L0-control` | `python-model-test/build/model_bundle/zipformer/fp32` | `BKMeeting/modelassets/.../zipformer/precompiled_qnn_onnx` + `zipformer_encoder_option1/*` | exact transcript control for host-side golden | low | 1 | control complete |
| `ZIP-L1-decoder-qnn` | emitted decoder-capable source bundle | AI Hub compile/live records for same lane | move `decoder` toward QNN while keeping joiner CPU | medium | 2 | pending |
| `ZIP-L2-decoder-joiner-qnn` | emitted decoder+joiner source bundle | AI Hub compile/live records for same lane | move both `decoder` and `joiner` toward QNN | high | 3 | pending |
| `ZIP-L3-all-three-cohesive` | emitted all-three source bundle | AI Hub compile/live records for same lane | optional cohesive recipe family | very high | 4 | pending |

## Golden Rules

- A lane only survives if it passes the host-side golden gate first.
- A surviving host-side lane still cannot enter app benchmarks until it has been uploaded to AI Hub and compiled.
- A compiled lane still cannot be promoted to shipping until Snapdragon validation later confirms the same winner.
