# ASR Post-process Design

This file is kept as a short design index for the ASR + punctuation integration.

## Current state

- ASR still owns the main recognition pipeline through `StreamingAsrOrchestrator`.
- Acoustic models now live in `modelassets/src/main/assets/models/asr/...` under variant-specific namespaces.
- The checked-in ASR runtime keeps only `encoder`, `decoder`, `joiner`, and `tokens.txt`; legacy `bpe.model` files are no longer part of the packaged model set.
- Punctuation is now a separate runtime that loads a manifest-driven ONNX bundle.
- The punctuation bundle is packaged from `modelassets/models/punctuation/vpcd`.
- Android no longer relies on the handwritten dictionary tokenizer.
- `app/src/main/baseassets` is now the only base-app asset source. Debug APK tasks can mirror `modelassets` into the base APK for local development, while `bundleDebug` keeps those assets in the asset pack only.

## Runtime boundary

- ASR decoding produces `DecodedTokensResult`.
- `ModelPathResolver` caches only the three ONNX graphs locally for ASR; token vocabulary is read from `tokens.txt` in the namespaced asset directory.
- `PunctuationRuntime` decides whether post-processing is enabled and which bundle is active.
- `PunctuationProcessor` loads the punctuation model and tokenizer sessions.
- `PunctuationInferenceEngine` performs greedy generation.
- The final text flows back into the ASR pipeline as the post-processed transcript.

## Source of truth

- Python export contract: `python-model-test/android_bundle/README.md`
- Android asset-pack packaging: `bkmeeting/modelassets/README.md`
- Android runtime and end-to-end usage: `bkmeeting/docs/postprocess/README.md`
