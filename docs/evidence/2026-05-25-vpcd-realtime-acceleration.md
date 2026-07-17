# Loại bỏ evidence hiệu năng Android VPCD legacy

Các số đo VPCD acceleration trước đây dùng artifact có trước clean rebuild và golden set hai mẫu. Canonical VPCD hiện tại có compiled bytes và target identity khác, vì vậy các số latency, package size và output đó không còn là current evidence.

## Kết luận vẫn hữu ích

- Tokenizer và autoregressive orchestration vẫn chạy CPU ngay cả khi model session chạy QNN HTP.
- `FULL_TRANSCRIPT` vẫn là shipped strategy an toàn về chất lượng.
- Bounded-tail và overlap strategies phải qua output quality gate trước khi xem xét latency.
- `FAST_PROMOTE_THEN_REFINE` chỉ là implementation strategy đáng đánh giá lại, không phải current performance winner.
- Phải tách model-level invocation timing khỏi full punctuation loop và app final-output timing.

## Evidence không hợp lệ cho model hiện tại

- host session/process latency cũ;
- Android punctuation-promotion và final-total latency cũ;
- deployment ZIP, bundle và external-data size cũ;
- strict/cloud smoke cũ nếu dùng làm proof cho VPCD checksum hiện tại;
- mọi winner/fallback label sinh từ experiment hai mẫu đã retired.

Current model quality và artifact provenance nằm trong [Bản ghi artifact model quantized hiện tại](2026-05-24-model-quantization-and-artifact-refresh.md). Chỉ ghi Android performance evidence mới sau khi QDC payload checksum khớp canonical upstream record và same-device CPU–NPU benchmark vượt qua quality/placement gates.
