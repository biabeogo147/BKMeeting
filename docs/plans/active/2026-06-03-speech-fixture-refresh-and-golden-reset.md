# Speech Fixture Refresh And Golden Reset Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the old two-sample speech fixture set with a new ten-sample set, then regenerate `Zipformer` expected outputs and `VPCD` golden samples from the outputs of the current models without running any new quantization or AI Hub compile jobs.

**Architecture:** Keep `sample-1.mp3` as the stable default app sample so `TEST SAMPLE` and existing smoke flows do not need behavior changes, then delete the old `sample-2.wav` and replace the fixture inventory with nine new deterministic samples extracted from `E:\data\vlsp2020_vinai_100h`. Regenerate fixture JSONL files from the outputs of the existing active bundle variants, variant by variant, so the new truth set reflects what the current models actually emit today instead of introducing a new external transcript target.

**Tech Stack:** PowerShell, Python 3, Parquet audio extraction, UTF-8 JSONL fixtures, `python-model-test` bundle/runtime helpers, `BKMeeting` modelassets bundles, existing `Zipformer` and `VPCD` inference paths.

---

## Scope And Intent

This plan intentionally does **not**:

- retrain any model
- quantize any new model
- submit any Qualcomm AI Hub compile/inference job
- change the default app recognition flow away from `sample-1`

This plan **does**:

- replace the fixture inventory
- widen sample coverage from `2` to `10`
- reset `Zipformer` and `VPCD` fixture truth files to current-model outputs
- keep Vietnamese diacritics intact in all committed JSONL outputs

## Current Context

Current speech assets:

- `BKMeeting/app/src/main/baseassets/speech/sample-1.mp3`
- `BKMeeting/app/src/main/baseassets/speech/sample-2.wav`
- `python-model-test/assets/speech/sample-1.mp3`
- `python-model-test/assets/speech/sample-2.wav`

Current active bundle fixtures:

- `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/sample_manifest.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/expected_outputs.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/sample_manifest.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/expected_outputs.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/sample_manifest.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/expected_outputs.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/vpcd_balanced/golden_samples.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/qnn_fixed_1024x128/golden_samples.jsonl`
- `BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl`

Important boundary:

- `Zipformer` fixture audio paths are repo-relative paths like `assets/speech/sample-1.mp3`
- Python-side fixture evaluation resolves those paths inside `python-model-test`
- Android-side sample playback resolves them inside `BKMeeting/app/src/main/baseassets/speech`

So the fixture audio set must stay mirrored in **both** repos.

## Recommended Design Choice

Two approaches are possible.

### Option A: One canonical output set, copied to all bundle variants

Pros:

- fewer regeneration passes
- simpler fixture maintenance

Cons:

- can hide real output drift between `fp32`, `qnn_u16u8`, and `precompiled_qnn_onnx`
- does not follow the user's instruction closely enough when current model outputs differ by variant

### Option B: Variant-local fixture truth per active bundle variant

Pros:

- each `expected_outputs.jsonl` and `golden_samples.jsonl` reflects the output of the exact current bundle variant
- matches the user's instruction: `use the current model output as the new truth`
- avoids silently normalizing away current variant differences

Cons:

- more regeneration work
- more fixtures to validate

### Recommendation

Use **Option B**.

That means:

- regenerate `Zipformer` `expected_outputs.jsonl` separately for:
  - `fp32`
  - `qnn_u16u8`
  - `precompiled_qnn_onnx`
- regenerate `VPCD` `golden_samples.jsonl` separately for:
  - `vpcd_balanced`
  - `qnn_fixed_1024x128`
  - `precompiled_qnn_onnx`

## Sample Selection Policy

The new fixture set should contain:

- existing `sample-1.mp3`
- new `sample-2.wav` through `sample-10.wav`

Recommended deterministic selection rules for the nine new VLSP rows:

1. source only from `E:\data\vlsp2020_vinai_100h\data\train-*.parquet`
2. non-empty transcription
3. transcription contains Vietnamese diacritics
4. no duplicate transcript after whitespace normalization
5. audio duration is short-to-medium and practical for local fixture use
   - recommended target window: roughly `2s` to `15s`
6. row can be exported reproducibly as mono `wav`

The implementation should record for each selected row:

- parquet shard name
- row index inside shard
- original transcription
- exported sample ID

That selection record should be written to a generated build artifact, not hard-coded only in memory.

## Naming And Format Policy

Keep:

- `sample-1.mp3`

Replace and add:

- delete old `sample-2.wav`
- create new:
  - `sample-2.wav`
  - `sample-3.wav`
  - `sample-4.wav`
  - `sample-5.wav`
  - `sample-6.wav`
  - `sample-7.wav`
  - `sample-8.wav`
  - `sample-9.wav`
  - `sample-10.wav`

Recommended export format for new samples:

- `wav`

Reason:

- deterministic export from Parquet audio arrays
- no MP3 re-encode ambiguity for new fixtures
- simpler local tooling

## Data Truth Policy

### Zipformer

For `Zipformer`, the fixture truth file is:

- `expected_outputs.jsonl`

It should store the **actual current model output text** for each variant and sample.

### VPCD

For `VPCD`, the fixture truth file is:

- `golden_samples.jsonl`

It should store:

- `raw_text`
  - derived from the current upstream text fed into punctuation for that sample
- `input_ids`
  - produced by the current tokenizer for that `raw_text`
- `expected_output`
  - actual current punctuation-model output

The recommended source for `raw_text` is the current `Zipformer` output that the punctuation model would realistically receive for the same audio sample, normalized according to the current `VPCD` input policy.

This keeps the punctuation golden set aligned with the real end-to-end app pipeline instead of a manually edited transcript.

## UTF-8 And Vietnamese Text Policy

All regenerated fixture files must be written as UTF-8 and must preserve Vietnamese diacritics.

The implementation must explicitly verify that:

- `expected_outputs.jsonl` contains readable Vietnamese text with dấu
- `golden_samples.jsonl` contains readable Vietnamese text with dấu
- no mojibake forms like `CHÃ€O`, `Ä`, or broken combining sequences are introduced

---

### Task 1: Freeze The Fixture Selection And Extraction Workflow

**Files:**
- Create: `python-model-test/scripts/select_vlsp_fixture_samples.py`
- Create: `python-model-test/build/fixture_refresh/selected_vlsp_samples.jsonl`
- Read: `E:\data\vlsp2020_vinai_100h\README.md`
- Read: `E:\data\vlsp2020_vinai_100h\data\train-*.parquet`

- [ ] **Step 1: Write the selection script skeleton**

The script should:

- scan Parquet shards
- read rows incrementally
- apply the deterministic selection rules
- export a machine-readable selection manifest

- [ ] **Step 2: Define the exported manifest schema**

Each selected row should record:

- `sample_id`
- `source_shard`
- `source_row_index`
- `target_audio_path`
- `original_transcription`
- `duration_seconds`

- [ ] **Step 3: Run the selector in dry-run mode**

Run:

```powershell
python python-model-test/scripts/select_vlsp_fixture_samples.py --dataset-root E:\data\vlsp2020_vinai_100h --count 9 --dry-run --output python-model-test/build/fixture_refresh/selected_vlsp_samples.jsonl
```

Expected:

- exactly `9` candidate rows selected
- all rows satisfy the transcription and duration filters
- the output manifest is written

- [ ] **Step 4: Sanity-check diacritics before extraction**

Run:

```powershell
Get-Content python-model-test/build/fixture_refresh/selected_vlsp_samples.jsonl -Encoding UTF8
```

Expected:

- visible Vietnamese diacritics in the stored source transcription fields

**Task 1 success gate:**

- selection is deterministic
- the nine new rows are traceable back to shard + row index
- Vietnamese diacritics are present before any model inference starts

---

### Task 2: Refresh Shared Speech Assets In Both Repos

**Files:**
- Modify: `BKMeeting/app/src/main/baseassets/speech/`
- Modify: `python-model-test/assets/speech/`
- Delete: `BKMeeting/app/src/main/baseassets/speech/sample-2.wav`
- Delete: `python-model-test/assets/speech/sample-2.wav`

- [ ] **Step 1: Export the nine selected rows to local WAV files**

The extraction path should emit:

- `sample-2.wav` through `sample-10.wav`

into a temporary build folder first.

- [ ] **Step 2: Copy the new nine WAV files into `python-model-test/assets/speech/`**

Keep:

- `sample-1.mp3`

Delete and replace:

- old `sample-2.wav`

Add:

- `sample-2.wav` through `sample-10.wav`

- [ ] **Step 3: Mirror the same nine WAV files into `BKMeeting/app/src/main/baseassets/speech/`**

Keep:

- `sample-1.mp3`

Delete and replace:

- old `sample-2.wav`

Add:

- `sample-2.wav` through `sample-10.wav`

- [ ] **Step 4: Verify both asset directories now contain exactly ten samples**

Run:

```powershell
Get-ChildItem BKMeeting/app/src/main/baseassets/speech | Select-Object Name
Get-ChildItem python-model-test/assets/speech | Select-Object Name
```

Expected:

- both directories contain:
  - `sample-1.mp3`
  - `sample-2.wav` .. `sample-10.wav`

**Task 2 success gate:**

- both repos contain the same ten sample assets
- old `sample-2.wav` content is gone
- `sample-1.mp3` remains unchanged for app default behavior

---

### Task 3: Regenerate Zipformer Fixture Manifests From Current Bundle Outputs

**Files:**
- Modify: `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/sample_manifest.jsonl`
- Modify: `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/expected_outputs.jsonl`
- Modify: `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/sample_manifest.jsonl`
- Modify: `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/qnn_u16u8/expected_outputs.jsonl`
- Modify: `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/sample_manifest.jsonl`
- Modify: `BKMeeting/modelassets/src/main/assets/models/asr/zipformer/precompiled_qnn_onnx/expected_outputs.jsonl`
- Modify: `python-model-test/src/quantize/zipformer_bundle.py`
- Create: `python-model-test/scripts/regenerate_zipformer_fixtures.py`

- [ ] **Step 1: Update the default fixture inventory in `zipformer_bundle.py`**

The default list must move from `2` samples to `10` samples and must reference:

- `assets/speech/sample-1.mp3`
- `assets/speech/sample-2.wav`
- ...
- `assets/speech/sample-10.wav`

- [ ] **Step 2: Generate a fresh ten-row `sample_manifest.jsonl`**

Every active `Zipformer` bundle namespace should point to the same audio fixture inventory:

- `sample-1` through `sample-10`

- [ ] **Step 3: Run the current `fp32` bundle and capture actual outputs**

Run the new regeneration helper against the current `fp32` bundle and write:

- `expected_outputs.jsonl`

from actual model outputs, not from dataset transcripts.

- [ ] **Step 4: Repeat for `qnn_u16u8`**

Capture current outputs separately for the staged quantized bundle.

- [ ] **Step 5: Repeat for `precompiled_qnn_onnx`**

Capture current outputs separately for the precompiled active bundle.

- [ ] **Step 6: Overwrite old two-row fixtures instead of appending**

The final committed files must contain only the new ten-sample set.

- [ ] **Step 7: Verify UTF-8 and row counts**

Run:

```powershell
Get-Content BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/expected_outputs.jsonl -Encoding UTF8
Get-Content BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/sample_manifest.jsonl -Encoding UTF8
```

Expected:

- exactly `10` rows in each file
- visible Vietnamese diacritics in expected texts

**Task 3 success gate:**

- all active `Zipformer` bundle variants now point at the same ten audio fixtures
- each variant has a ten-row `expected_outputs.jsonl`
- no old two-row fixture content remains

---

### Task 4: Regenerate VPCD Golden Samples From Current Model Outputs

**Files:**
- Modify: `BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/vpcd_balanced/golden_samples.jsonl`
- Modify: `BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/qnn_fixed_1024x128/golden_samples.jsonl`
- Modify: `BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl`
- Create: `python-model-test/scripts/regenerate_vpcd_golden.py`

- [ ] **Step 1: Define the raw-text source for punctuation**

Use the current upstream ASR text that `VPCD` would realistically consume for the same sample.

Recommended policy:

- derive `raw_text` from the current `Zipformer` output
- normalize according to the current `VPCD` input casing policy

- [ ] **Step 2: Compute `input_ids` with the current tokenizer**

Each row in `golden_samples.jsonl` must store:

- `raw_text`
- `input_ids`
- `expected_output`

- [ ] **Step 3: Run the current `vpcd_balanced` bundle on the ten samples**

Capture actual punctuation outputs and write a fresh ten-row `golden_samples.jsonl`.

- [ ] **Step 4: Repeat for `qnn_fixed_1024x128`**

Capture actual punctuation outputs and overwrite the old fixture file.

- [ ] **Step 5: Repeat for `precompiled_qnn_onnx`**

Capture actual punctuation outputs and overwrite the old fixture file.

- [ ] **Step 6: Verify UTF-8 and row counts**

Run:

```powershell
Get-Content BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl -Encoding UTF8
```

Expected:

- exactly `10` rows
- readable Vietnamese text with dấu
- no mojibake

**Task 4 success gate:**

- each active `VPCD` bundle variant has a fresh ten-row `golden_samples.jsonl`
- `raw_text` and `expected_output` reflect current model behavior, not old handcrafted samples

---

### Task 5: Update Tests And Utilities That Still Assume Two Samples

**Files:**
- Modify: `python-model-test/test/test_zipformer_bundle.py`
- Modify: `python-model-test/test/test_zipformer_quantize.py`
- Modify: `python-model-test/test/test_aihub_evaluation.py`
- Modify: `python-model-test/test/README.md`
- Search-and-update any remaining source or test files that hard-code `sample-2.wav` as the final fixture inventory

- [ ] **Step 1: Update tests that assume the old two-sample fixture set**

Search for:

- `sample-2.wav`
- `sample_count = 2`
- hard-coded two-row fixture expectations

- [ ] **Step 2: Update helper docs only where they describe the active fixture inventory**

Do not rewrite historical archive docs.

- [ ] **Step 3: Keep `sample-1` hard-coded runtime tests stable unless they truly depend on the wider fixture set**

This scope should not force changes to:

- `TEST SAMPLE`
- `AsrViewModel` default sample path
- app smoke tests that only target `sample-1`

**Task 5 success gate:**

- no active test or helper breaks just because fixture count increased from `2` to `10`
- historical docs are left alone unless they are canonical current-state docs

---

### Task 6: Verification

**Files:**
- Test: `python-model-test/test/test_zipformer_bundle.py`
- Test: `python-model-test/test/test_vpcd_bundle.py`
- Test: `python-model-test/test/test_aihub_evaluation.py`
- Test: `BKMeeting/app/src/androidTest/java/com/navis/bkacs/asr/bundle/ZipformerBundleParityTest.java`
- Test: `BKMeeting/app/src/androidTest/java/com/navis/bkacs/postprocess/runtime/PunctuationBundleGoldenOutputTest.java`

- [ ] **Step 1: Run Python bundle-focused tests**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\python-model-test
python -m pytest test/test_zipformer_bundle.py test/test_vpcd_bundle.py test/test_aihub_evaluation.py -q
```

Expected:

- tests pass with the new ten-row fixture inventory

- [ ] **Step 2: Run focused Android bundle/golden instrumentation**

Run:

```powershell
cd D:\DS-AI\BKMeeting-Research\BKMeeting
.\gradlew.bat :app:assembleCpuCompatDebug :app:assembleCpuCompatDebugAndroidTest --no-daemon
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.asr.bundle.ZipformerBundleParityTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 shell am instrument -w -e class com.navis.bkacs.postprocess.runtime.PunctuationBundleGoldenOutputTest com.navis.bkacs.test/androidx.test.runner.AndroidJUnitRunner
```

Expected:

- Android can still read the refreshed fixture files
- parity and punctuation golden checks stay green

- [ ] **Step 3: Count rows in every active fixture file**

Run:

```powershell
Get-Content BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/sample_manifest.jsonl | Measure-Object -Line
Get-Content BKMeeting/modelassets/src/main/assets/models/asr/zipformer/fp32/expected_outputs.jsonl | Measure-Object -Line
Get-Content BKMeeting/modelassets/src/main/assets/models/punctuation/vpcd/precompiled_qnn_onnx/golden_samples.jsonl | Measure-Object -Line
```

Expected:

- each target file reports `10` lines

- [ ] **Step 4: Verify the old sample is truly removed from active two-row assumptions**

Check that:

- no active fixture file still has only two rows
- no active canonical doc still says the fixture set is two samples unless that statement is intentionally historical

**Task 6 success gate:**

- both repos load the new ten-sample fixture set successfully
- `Zipformer` and `VPCD` truth files are regenerated from current-model outputs
- Vietnamese diacritics are preserved in committed JSONL files

---

## Final Acceptance Criteria

- `BKMeeting/app/src/main/baseassets/speech/` contains:
  - `sample-1.mp3`
  - `sample-2.wav` .. `sample-10.wav`
- `python-model-test/assets/speech/` contains the same ten samples
- old `sample-2.wav` content is removed
- all active `Zipformer` bundle variants have ten-row:
  - `sample_manifest.jsonl`
  - `expected_outputs.jsonl`
- all active `VPCD` bundle variants have ten-row:
  - `golden_samples.jsonl`
- all regenerated truth files are UTF-8 and contain readable Vietnamese text with dấu
- no quantization or AI Hub compile step is run
- all truth files reflect the outputs of the current models as they exist today
