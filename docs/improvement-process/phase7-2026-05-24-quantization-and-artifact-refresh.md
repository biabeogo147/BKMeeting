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

## Next Step

`Task 3` can now start for real:

1. run `VPCD-L1-parity-matmul-only`
2. gate it with `eval_vpcd_golden.py`
3. only if it passes, upload and compile on AI Hub
4. only after compile succeeds, move it into app benchmark comparison
