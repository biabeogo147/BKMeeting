# Runtime Configuration

Runtime behavior mặc định nằm trong `app/src/main/baseassets/asr_config.json`. Model configuration không nằm trong file này: build surface chọn artifact bằng `model-index.json`.

## Inference behavior

| Key | Default | Ý nghĩa |
|---|---:|---|
| `useEncoderOutputLength` | `false` | Dùng encoder output-length khi contract cho phép. |
| `enableIncrementalPartialDecode` | `true` | Resume partial decode từ checkpoint. |
| `enablePartialDecodePolicy` | `true` | Dùng beam/mode riêng cho partial và final. |
| `enablePartialDecodeCoalescing` | `false` | Cho phép latest-only async coalescing khi bật. |
| `enableAsynchronousFinalPunctuation` | `true` | Emit raw final trước khi VPCD hoàn tất. |

Không có alias cho numbered experiment keys cũ.

## Model policy

`AsrConfig.ModelConfig` chỉ giữ `modelFamily=zipformer`; `PostProcessConfig.ModelConfig` chỉ giữ `modelFamily=vpcd` và behavior `isRealtime`. Không có assets directory, manifest filename, display name hoặc model selector trong public config.

| Build surface | Zipformer | VPCD |
|---|---|---|
| `cpuCompat` | FP32 encoder/decoder/joiner trên CPU | FP32 model và tokenizer/loop trên CPU |
| `qnnOfficialArm64` | compiled encoder trên HTP; decoder/joiner CPU | compiled model trên HTP; tokenizer/loop CPU |
| `benchmark` | external repository request quyết định FP32 hoặc NPU | external repository request quyết định FP32 hoặc NPU |

QNN main app dùng `QNN_HTP_STRICT`; primary component load/inference failure chặn session. CPU build không đăng ký QNN.

## Related settings

- `partialBeamSize=1`, `finalBeamSize=5`, `partialDecodeMode=BEAM`.
- `emitPartialIntervalMs=200`, `maxBufferedChunks=80`.
- CPU defaults: `intraOpThreads=2`, `interOpThreads=1`.
- `postProcess.enabled=true`, strategy mặc định `FULL_TRANSCRIPT`.
- `ui.liveControlsEnabled=false`: sample-first UI.

Khi đổi semantics, cập nhật config object, loader, JSON, unit tests và tài liệu này.
