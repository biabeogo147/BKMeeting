# ASR Post-process Design

This file is kept as a short design index for the ASR + punctuation integration.

## Current state

- ASR still owns the main recognition pipeline through `StreamingAsrOrchestrator`.
- Punctuation is now a separate runtime that loads a manifest-driven ONNX bundle.
- The punctuation bundle is packaged from `modelassets/models/punctuation/vpcd`.
- Android no longer relies on the handwritten dictionary tokenizer.

## Runtime boundary

- ASR decoding produces `DecodedTokensResult`.
- `PunctuationRuntime` decides whether post-processing is enabled and which bundle is active.
- `PunctuationProcessor` loads the punctuation model and tokenizer sessions.
- `PunctuationInferenceEngine` performs greedy generation.
- The final text flows back into the ASR pipeline as the post-processed transcript.

## Source of truth

- Python export contract: `python-model-test/android_bundle/README.md`
- Android asset-pack packaging: `bkmeeting/modelassets/README.md`
- Android runtime and end-to-end usage: `bkmeeting/docs/postprocess/README.md`