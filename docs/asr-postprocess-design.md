# ASR And Post-process Design

This document is the short architecture index for the current Android ASR and punctuation runtime.

## Runtime summary

- `StreamingAsrOrchestrator` still owns the top-level recognition pipeline.
- `PunctuationRuntime` still owns punctuation post-processing.
- Both punctuation and Zipformer now resolve bundle assets through the shared `com.navis.bkacs.modelbundle` layer.
- `StreamingInferenceEngine` now loads `tokens.txt` from the resolved local model path, not directly from `assets/...`.

## Shared bundle flow

1. Python exports a bundle with `bundle_manifest.json`.
2. `modelassets` packages that bundle under `models/...`.
3. Android resolves the bundle through `ModelBundleAssetResolver`.
4. Runtime artifacts are copied into `filesDir/<namespace>`.
5. The app opens the staged local files from there.

For fixed-shape ASR bundles such as `zipformer/qnn_u16u8`, Android also treats the manifest as the source of truth for encoder shape metadata. `StreamingInferenceEngine` resolves `fixed_encoder_frames` from the bundle manifest, and `BeamSearchTransducerDecoder` pads encoder features to that frame count while still passing the real frame count through `x_lens`.

That flow is now shared by:

- punctuation `models/punctuation/vpcd`
- Zipformer FP32 `models/asr/zipformer/fp32`
- Zipformer QNN candidate `models/asr/zipformer/qnn_u16u8`

## ASR model split

### Bundle-backed

- `zipformer/fp32`
- `zipformer/qnn_u16u8`

These models use:

- `bundle_manifest.json`
- `encoder.onnx`
- `decoder.onnx`
- `joiner.onnx`
- `tokens.txt`

For quantized fixed-shape variants, the runtime must honor `metadata.fixed_encoder_frames` or the equivalent `metadata.fixed_input_shapes.encoder.x[1]` value from the manifest.

### Legacy raw fallback

- `vietasr-finetune/fp32`
- `vietasr-finetune/int8`

These models still use the older raw asset layout for now.

## Post-process split

Punctuation uses the same shared bundle staging flow, but its runtime artifacts are:

- `model.mobile.onnx`
- `tokenizer.encode.onnx`
- `tokenizer.decode.onnx`
- `tokenizer.to_model_id_map.json`
- `tokenizer.from_model_id_map.json`

`OrtPunctuationTokenizer` reads tokenizer metadata such as `pad_token_id`, `eos_token_id`, and `max_source_length` from the shared bundle manifest metadata.

## Debug vs bundle behavior

- `assembleDebug`, `installDebug`, and instrumentation tasks mirror `modelassets` into the base debug APK so local development works directly from the IDE/emulator.
- `bundleDebug` keeps the same model files in the install-time asset pack path.
- The runtime paths stay consistent in both modes because the app always resolves through `models/...`.

## Verification coverage

- Unit tests cover the shared `modelbundle` core, punctuation bundle mapping, and ASR bundle mapping.
- `OrtPunctuationTokenizerParityTest` verifies punctuation tokenizer parity on device.
- `ZipformerBundleParityTest` verifies the bundle-backed Zipformer runtime on device using the stable Android golden-sample fixture subset.

## Related docs

- `bkmeeting/modelassets/README.md`
- `bkmeeting/docs/postprocess/README.md`
- `python-model-test/README.md`
