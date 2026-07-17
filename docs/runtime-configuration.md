# Runtime Configuration

Runtime config mặc định được track tại `app/src/main/baseassets/asr_config.json`. `AsrConfigLoader` đọc JSON thành `RecognitionSessionConfig`; giá trị thiếu dùng defaults từ các config object. Config override chỉ hợp lệ khi dùng keys hiện hành—không có compatibility alias cho numbered experiment keys cũ.

## Inference behavior keys

| Key | Default | Ý nghĩa |
|---|---:|---|
| `useEncoderOutputLength` | `false` | Dùng output-length tensor của encoder; khi tắt decoder dùng fallback length đã kiểm soát. |
| `enableIncrementalPartialDecode` | `true` | Resume partial decode từ checkpoint thay vì luôn full re-decode khi contract cho phép. |
| `enablePartialDecodePolicy` | `true` | Áp dụng policy riêng cho first partial, partial beam/mode và final beam. |
| `enablePartialDecodeCoalescing` | `false` | Cho phép một decode in-flight và một latest pending request; mặc định chạy inline để giữ behavior hiện hành. |
| `enableAsynchronousFinalPunctuation` | `true` | Emit raw final trước rồi chạy punctuation promotion trên executor riêng. |

Toggle buffering/allocation cũ đã bị xóa vì production code không hề phân nhánh theo nó; tối ưu buffer/DSP hiện là behavior vô điều kiện có test parity.

## Các inference fields liên quan

- `partialBeamSize=1`, `finalBeamSize=5`, `partialDecodeMode=BEAM`: policy của decoder.
- `emitPartialIntervalMs=200`: nhịp tối thiểu cho live partial; sample mode áp dụng throttle riêng.
- `maxBufferedChunks=80`: giới hạn queue/backpressure.
- `intraOpThreads=2`, `interOpThreads=1`: CPU session defaults dùng cho app và benchmark control.
- `enableTokenTimestamps=true`: xuất timestamp khi decoder có dữ liệu phù hợp.

## Execution modes

| Mode | Contract |
|---|---|
| `CPU_ONLY` | Không đăng ký QNN; dùng CPU control path. |
| `AUTO_QNN_HTP_THEN_CPU` | Ưu tiên QNN HTP, cho phép controlled fallback. Không dùng để chứng minh strict NPU. |
| `QNN_HTP_STRICT` | Đăng ký QNN HTP và cấm CPU Execution Provider fallback. Dùng cho device proof. |
| `QNN_CPU_TEST` | QNN CPU backend cho kiểm tra integration đặc thù; không tương đương HTP. |

Execution mode cho ASR và punctuation có thể khác nhau. Provider assignment là theo component: Zipformer compiled encoder có thể là QNN HTP trong khi decoder/joiner vẫn CPU; VPCD tokenizer/autoregressive loop vẫn CPU dù model session là QNN HTP.

## UI và punctuation defaults

- `ui.liveControlsEnabled=false`: shipped UI ưu tiên sample flow.
- `pipeline.enableVad=true`.
- `postProcess.enabled=true`.
- punctuation strategy mặc định `FULL_TRANSCRIPT` để giữ quality-safe behavior.

## Breaking migration

Đây là contract breaking có chủ đích. Config ngoài repo phải đổi sang năm keys trên trước khi được dùng. Loader không đọc key cũ, không log warning để tiếp tục ngầm và không duy trì field chuyển tiếp. Cách xác minh migration:

```bash
./gradlew :app:testCpuCompatDebugUnitTest --tests "com.navis.bkacs.asr.api.AsrConfigTest" --tests "com.navis.bkacs.asr.api.AsrConfigLoaderTest"
```

Khi đổi default hoặc semantics, cập nhật đồng thời `AsrConfig`, `AsrConfigLoader`, `asr_config.json`, tests và tài liệu này.
