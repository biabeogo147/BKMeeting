# ASR And Post-process Design

This document is the short architecture index for the current Android ASR and punctuation runtime.

## Runtime summary

- `StreamingAsrOrchestrator` still owns the top-level recognition pipeline.
- `PunctuationRuntime` still owns punctuation post-processing.
- Both punctuation and Zipformer now resolve bundle assets through the shared `com.navis.bkacs.modelbundle` layer.
- `StreamingInferenceEngine` now loads `tokens.txt` from the resolved local model path, not directly from `assets/...`.
- ASR and punctuation session managers now use shared runtime provider scaffolding so CPU, AUTO QNN fallback, strict QNN validation, and QNN CPU smoke modes can share one configuration path.

## Shared bundle flow

1. Python exports a bundle with `bundle_manifest.json`.
2. `modelassets` packages the bundles under `models/...`.
3. Android resolves the bundle through `ModelBundleAssetResolver`.
4. Runtime artifacts are copied into `filesDir/<namespace>`.
5. The app opens the staged local files from there.

For fixed-shape ASR bundles such as `zipformer/qnn_u16u8`, Android also treats the manifest as the source of truth for encoder shape metadata. `StreamingInferenceEngine` resolves `fixed_encoder_frames` from the bundle manifest, and `BeamSearchTransducerDecoder` pads encoder features to that frame count while still passing the real frame count through `x_lens`.

That flow is now shared by:

- punctuation `models/punctuation/vpcd/vpcd_balanced`
- punctuation QNN candidate `models/punctuation/vpcd/qnn_fixed_1024x128`
- Zipformer FP32 `models/asr/zipformer/fp32`
- Zipformer QNN candidate `models/asr/zipformer/qnn_u16u8`

## Runtime provider policy

The current Java runtime supports these modes:

- `CPU_ONLY`: current safe default for every model family.
- `AUTO_QNN_HTP_THEN_CPU`: try QNN for quantized fixed-shape candidates, then recreate CPU sessions if QNN setup fails.
- `QNN_HTP_STRICT`: validation-only mode that disables ORT CPU EP fallback for requested QNN sessions.
- `QNN_CPU_TEST`: smoke mode for QNN provider wiring, not production acceleration.

Provider assignment is deliberately component-level:

- Zipformer `qnn_u16u8`: encoder is the first QNN HTP target; decoder and joiner stay CPU in AUTO mode.
- VPCD `qnn_fixed_1024x128`: punctuation `model.mobile.onnx` is the QNN HTP target; tokenizer encode/decode graphs stay CPU.
- Dynamic VPCD `models/punctuation/vpcd/vpcd_balanced`: CPU only because it is the active CPU-safe baseline and does not declare fixed-shape readiness.

Real QNN execution is still blocked on the custom QNN-enabled ONNX Runtime Android package and native QNN/HTP libraries. The app-level provider scaffolding is present so that packaging swap can be validated without changing the bundle contract again.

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
- Unit tests cover runtime config defaults, parsing, provider assignment, QNN provider options, and session option creation.
- `OrtPunctuationTokenizerParityTest` verifies punctuation tokenizer parity on device.
- `ZipformerBundleParityTest` verifies the FP32 bundle-backed Zipformer runtime on device using the stable Android golden-sample fixture subset. The quantized `qnn_u16u8` path is gated on runnable/no-decode-error/non-empty transcript instead of exact FP32 transcript parity.

## Related docs

- `bkmeeting/modelassets/README.md`
- `bkmeeting/docs/postprocess/README.md`
- `bkmeeting/docs/qnn-device-validation.md`
- `bkmeeting/docs/qnn-runtime-build.md`
- `python-model-test/README.md`
