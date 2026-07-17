# Các quyết định hành vi của Streaming ASR

Các CPU/emulator measurements ban đầu dùng model bytes có trước clean rebuild hiện tại. Absolute và relative latency đã được retire; không được so chúng với AIMET/compiled Zipformer artifact hiện tại.

## Behavior decisions còn hiệu lực

- Incremental partial decode tiếp tục bật vì checkpoint resume giảm decoder/joiner work lặp lại trong khi giữ partial-output semantics.
- Partial-decode policy tiếp tục bật để tách first-partial, partial và final beam behavior.
- Partial-decode coalescing mặc định tắt vì historical harness cho thấy trade-off về quality/responsiveness dù queue depth đã được bound.
- Encoder output length mặc định tắt cho tới khi output contract của nó được promote độc lập.
- Buffer và Digital Signal Processing scratch reuse là implementation details chạy vô điều kiện, có parity tests, không phải runtime identities.

## Ranh giới validity

Các kết luận trên chỉ mô tả code behavior. Không có historical time-to-first-partial, final latency, session-run count hoặc percentage improvement nào là performance claim của model hiện tại. Phải rerun realtime Android benchmark sau khi canonical Zipformer checksum được stage trước khi đổi defaults hoặc công bố latency comparison mới.
