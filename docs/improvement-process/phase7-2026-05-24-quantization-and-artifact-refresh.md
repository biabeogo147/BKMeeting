# Phase 7 Progress Report

## Scope Completed In This Pass

- froze the lane matrix in [phase7-lane-matrix.md](/D:/DS-AI/BKMeeting-Research/BKMeeting/docs/qnn/phase7-lane-matrix.md)
- clarified the active plan so AI Hub compile is a mandatory gate for every surviving lane
- implemented three Phase 7 helper scripts in `python-model-test/scripts/`
  - `eval_vpcd_golden.py`
  - `eval_zipformer_golden.py`
  - `collect_phase7_candidate_metadata.py`
- implemented reusable helpers in `python-model-test/src/aihub/phase7.py`
- added unit coverage in `python-model-test/test/test_aihub_phase7.py`
- generated control metadata snapshots for the current shipping compiled bundles
- implemented `VPCD-L2 decoder_expanded` AIMET policy support in `python-model-test/src/quantize/projects/vpcd.py`
- recovered the interrupted AI Hub compile for `VPCD-L2` and wrote persistent `compile-run` / `live-run` records
- materialized an Android-ready bundle candidate for `VPCD-L2` under `python-model-test/build/phase7/android-bundles/`
- implemented `VPCD-L3 broader_attention_ffn` and `VPCD-L4 aggressive_int8` AIMET policy support, then ran both through the host-side golden gate
- implemented Zipformer component-bundle materialization so `decoder` and `joiner` can be promoted lane-by-lane without forcing an all-three quantized bundle
- ran `ZIP-L1` and `ZIP-L2` host-side golden gates, then captured AI Hub prepared/compile/live records for the surviving component lanes

## Key Discovery

The shipping `precompiled_qnn_onnx` bundles in `BKMeeting/modelassets/...` cannot be used directly for a host-side golden gate with plain `CPUExecutionProvider`, because they contain `QNNContext` artifacts.

So Phase 7 now uses two linked evidence surfaces:

1. `Host-side golden gate`
   - CPU-loadable source bundles under `python-model-test/build/model_bundle/...`
2. `Compiled artifact evidence`
   - shipping `precompiled_qnn_onnx` bundle metadata
   - AI Hub `prepared-artifact`, `compile-run`, `live-run`, and `hybrid-run` records

## Control Golden Results

### `VPCD-L0-control`

Host-side golden root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/model_bundle/vpcd/qnn_fixed_1024x128`

Report:

- [vpcd-l0-control-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l0-control-golden.json)

Result:

- `sample_count = 2`
- `exact_match_count = 2`
- `exact_match_rate = 1.0`
- `normalized_cer = 0.0`
- `canonical_exact_match = true`
- `critical_regression_count = 0`
- `passed = true`

## Phase 7 VPCD Candidate Results

### `VPCD-L1-parity-matmul-only`

Host-side candidate root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/candidates/vpcd-l1-parity-matmul-only`

Reports:

- [vpcd-l1-parity-matmul-only-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l1-parity-matmul-only-golden.json)
- [vpcd-l1-parity-matmul-only-host-metadata.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l1-parity-matmul-only-host-metadata.json)

Result:

- `sample_count = 2`
- `exact_match_count = 2`
- `exact_match_rate = 1.0`
- `normalized_cer = 0.0`
- `critical_regression_count = 0`
- `passed = true`

Important interpretation:

- `VPCD-L1` is not a new challenger lane anymore
- the current shipping compiled lane already corresponds to this parity-matmul-only recipe family
- so `L1` serves as the quantified bridge between the host-side golden harness and the shipping `precompiled_qnn_onnx` artifact

### `VPCD-L2-decoder-expanded`

Host-side candidate root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/candidates/vpcd-l2-decoder-expanded`

Reports:

- [vpcd-l2-decoder-expanded-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l2-decoder-expanded-golden.json)
- [vpcd-l2-decoder-expanded-host-metadata.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l2-decoder-expanded-host-metadata.json)
- [vpcd-l2-decoder-expanded-compiled-metadata.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l2-decoder-expanded-compiled-metadata.json)

Result:

- `sample_count = 2`
- `exact_match_count = 2`
- `exact_match_rate = 1.0`
- `normalized_cer = 0.0`
- `critical_regression_count = 0`
- `passed = true`

Quantization expansion compared to `L1`:

- `L1 quantizable_matmul_node_count = 96`
- `L2 quantizable_matmul_node_count = 264`
- `L1 excluded_node_count = 1765`
- `L2 excluded_node_count = 1`

This means `L2` is the first real Phase 7 VPCD challenger that materially expands quantized coverage while still staying golden-clean on the current host-side gate.

### `VPCD-L3-broader-attention-ffn`

Host-side candidate root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/candidates/vpcd-l3-broader-attention-ffn`

Report:

- [vpcd-l3-broader-attention-ffn-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l3-broader-attention-ffn-golden.json)

Result:

- `sample_count = 2`
- `exact_match_count = 0`
- `exact_match_rate = 0.0`
- `normalized_cer = 7.161538`
- `critical_regression_count = 5`
- `passed = false`

Interpretation:

- `L3` widened quantization too aggressively for the current VPCD graph family
- the model collapsed into repetitive punctuation/token noise on both golden samples
- because the host-side gate failed hard, there is no compile/live evidence for `L3`

### `VPCD-L4-aggressive-int8`

Host-side candidate root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/candidates/vpcd-l4-aggressive-int8`

Report:

- [vpcd-l4-aggressive-int8-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l4-aggressive-int8-golden.json)

Result:

- `sample_count = 2`
- `exact_match_count = 0`
- `exact_match_rate = 0.0`
- `normalized_cer = 9.753846`
- `critical_regression_count = 5`
- `passed = false`

Interpretation:

- `L4` performed even worse than `L3`
- int8 activations plus the broader policy are beyond the safe quality envelope for this punctuation model
- `L4` is rejected before any AI Hub compile attempt

## AI Hub Compile And Live Evidence

### `VPCD-L2-decoder-expanded`

Prepared record:

- [prepared-artifact-20260524-phase7-vpcd-l2.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet_decoder_expanded/prepared-artifact-20260524-phase7-vpcd-l2.json)

Compile record:

- [compile-run-20260524-phase7-vpcd-l2.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet_decoder_expanded/compile-run-20260524-phase7-vpcd-l2.json)

Live-run record:

- [live-run-20260524-phase7-vpcd-l2.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet_decoder_expanded/live-run-20260524-phase7-vpcd-l2.json)

Key fields:

- `compile job id = jgkrzz8w5`
- `target_model_id = mqp7o12vq`
- `device_name = Samsung Galaxy S23 (Family)`
- `qairt_version = 2.45`
- `compile_options = --target_runtime precompiled_qnn_onnx --truncate_64bit_io --qairt_version 2.45`
- `live inference job id = jgd7ww4rg`

Recovery note:

- the original compile submit had already succeeded
- the local script only crashed because the Windows console encoding could not print the AI Hub progress spinner
- the compile result was recovered safely by reloading job `jgkrzz8w5`, forcing `verbose = false`, and then writing the persistent compile record

## Deployment Packaging

Deployment package:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/deploy/vpcd/20260524-phase7-vpcd-l2`

Android-ready candidate bundle:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/android-bundles/vpcd-l2-decoder-expanded`

Bundle manifest:

- [bundle_manifest.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/android-bundles/vpcd-l2-decoder-expanded/bundle_manifest.json)

Current intent:

- this bundle is not promoted into `BKMeeting/modelassets` yet
- it is the prepared Android-side candidate to use in a later app benchmark or Snapdragon validation pass

## Hybrid Evidence Status

`VPCD-L2` does not yet have a completed `hybrid-run` record.

Reason:

- the current `run_vpcd_split_runtime_evaluation(...)` path issues many step-wise AI Hub inference jobs for one restored sentence
- that is workable for diagnostics, but it is too expensive and slow to use as the default evidence loop for every VPCD challenger lane

Current interpretation:

- `host golden` is complete
- `compile evidence` is complete
- `single live-run evidence` is complete
- `hybrid evidence` is still pending a cheaper loop or a later targeted diagnostic run

### `ZIP-L0-control`

Host-side golden root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/model_bundle/zipformer/fp32`

Report:

- [zip-l0-control-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/zip-l0-control-golden.json)

Result:

- `sample_count = 2`
- `exact_match_count = 2`
- `exact_match_rate = 1.0`
- `normalized_cer = 0.0`
- `critical_regression_count = 0`
- `passed = true`

## Phase 7 Zipformer Candidate Results

### `ZIP-L1-decoder-qnn`

Host-side candidate root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/candidates/zip-l1-decoder-qnn`

Reports:

- [zip-l1-decoder-qnn-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/zip-l1-decoder-qnn-golden.json)
- [zip-l1-decoder-qnn-compiled-metadata.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/zip-l1-decoder-qnn-compiled-metadata.json)

Result:

- `sample_count = 2`
- `exact_match_count = 2`
- `exact_match_rate = 1.0`
- `normalized_cer = 0.0`
- `critical_regression_count = 0`
- `passed = true`

AI Hub evidence:

- prepared: [prepared-artifact-20260524-phase7-zip-l1-decoder.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/zipformer_decoder_option1/prepared-artifact-20260524-phase7-zip-l1-decoder.json)
- compile: [compile-run-20260524-phase7-zip-l1-decoder.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/zipformer_decoder_option1/compile-run-20260524-phase7-zip-l1-decoder.json)
- live: [live-run-20260524-phase7-zip-l1-decoder.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/zipformer_decoder_option1/live-run-20260524-phase7-zip-l1-decoder.json)

Key fields:

- `compile job id = j5mv2xr95`
- `target_model_id = mnl4og0em`
- `live inference job id = jp8w9yoop`
- `input_specs = y: ((1, 2), int64)`

Interpretation:

- `ZIP-L1` proves the decoder can move to a quantized QNN-ready candidate without transcript drift on the current golden set
- this becomes the reusable decoder evidence base for all later Zipformer lanes that keep the same decoder artifact

### `ZIP-L2-decoder-joiner-qnn`

Host-side candidate root:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/candidates/zip-l2-decoder-joiner-qnn`

Reports:

- [zip-l2-decoder-joiner-qnn-golden.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/zip-l2-decoder-joiner-qnn-golden.json)
- [zip-l2-decoder-joiner-qnn-compiled-metadata.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/zip-l2-decoder-joiner-qnn-compiled-metadata.json)

Result:

- `sample_count = 2`
- `exact_match_count = 2`
- `exact_match_rate = 1.0`
- `normalized_cer = 0.0`
- `critical_regression_count = 0`
- `passed = true`

AI Hub evidence:

- decoder evidence is inherited from `ZIP-L1`
- joiner prepared: [prepared-artifact-20260524-phase7-zip-l2-joiner.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/zipformer_joiner_option1/prepared-artifact-20260524-phase7-zip-l2-joiner.json)
- joiner compile: [compile-run-20260524-phase7-zip-l2-joiner.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/zipformer_joiner_option1/compile-run-20260524-phase7-zip-l2-joiner.json)
- joiner live: [live-run-20260524-phase7-zip-l2-joiner.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/zipformer_joiner_option1/live-run-20260524-phase7-zip-l2-joiner.json)

Key fields:

- `compile job id = jgkrnxzn5`
- `target_model_id = mqyzjwx5n`
- `live inference job id = j56qj4jyg`
- `input_specs = encoder_out: ((1, 512), float32), decoder_out: ((1, 512), float32)`

Interpretation:

- `ZIP-L2` is the strongest surviving Zipformer challenger because it offloads farther than `L1` while preserving exact transcript parity
- this is the current Phase 7 Zipformer frontrunner for future app integration

### `ZIP-L3-all-three-cohesive`

Primary evidence:

- [quantization_report.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/quantize/zipformer/qnn_u16u8/quantization_report.json)

Observed outcome:

- the earlier all-three quantized evaluation already failed on `sample-2`
- the candidate also cannot be replayed cleanly through the current host-side Phase 7 harness because the ONNX external-data layout triggers a `HasExternalDataInMemory` loader failure

Interpretation:

- `ZIP-L3` is rejected for this pass
- there is no reason to spend AI Hub compile budget on this lane until the host-side quality issue is resolved first

## Shipping Compiled Metadata Snapshots

### `VPCD-L0-control`

Metadata:

- [vpcd-l0-control-metadata.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/vpcd-l0-control-metadata.json)

Important fields:

- `target_model_id = mn7w0673m`
- `device_name = Samsung Galaxy S23 (Family)`
- `qairt_version = 2.45`
- `compile_options = --target_runtime precompiled_qnn_onnx --truncate_64bit_io --qairt_version 2.45`

### `ZIP-L0-control`

Metadata:

- [zip-l0-control-metadata.json](D:/DS-AI/BKMeeting-Research/python-model-test/build/phase7/reports/zip-l0-control-metadata.json)

Important fields:

- `target_model_id = mmd24d33q`
- `device_name = Samsung Galaxy S23 (Family)`
- `qairt_version = 2.45`
- `compile_options = --target_runtime precompiled_qnn_onnx --truncate_64bit_io --qairt_version 2.45`

## Execution Notes

- the `speech2text` env needed `onnxruntime` upgraded to `1.26.0` so the Phase 7 harness could load the current source control bundles
- after that upgrade, the source control bundles ran correctly
- the shipping precompiled bundles still correctly fail host-side CPU loading, and the new scripts now explain why instead of leaving a raw ORT stack trace

## Current Winner Set

- `VPCD winner = VPCD-L2-decoder-expanded`
- `Zipformer winner = ZIP-L2-decoder-joiner-qnn`

Why these two:

- both pass the host-side golden gate cleanly
- both have compile/live evidence on the AI Hub side for the pieces they need
- both push quantized/QNN coverage farther than the safer fallback lanes

Fallback set if app integration needs the lowest-risk variants first:

- `VPCD fallback = VPCD-L1-parity-matmul-only`
- `Zipformer fallback = ZIP-L1-decoder-qnn`

## Next Step

The next useful move is no longer opening more Phase 7 lanes.

It is to wait for the later cloud-device session, then benchmark these winner lanes inside the Android app:

1. `VPCD-L2-decoder-expanded`
2. `ZIP-L2-decoder-joiner-qnn`
