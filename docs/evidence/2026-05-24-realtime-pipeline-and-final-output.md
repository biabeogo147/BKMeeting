# Contract Realtime Pipeline và Final Output

## Contract không phụ thuộc model bytes

Final output được tách thành hai user-visible events:

1. `RawFinalResult` được emit sau ASR finalization.
2. Punctuation chạy trên executor riêng và emit `FinalResult` khi promotion hoàn tất.

Pending promotion futures được đăng ký và drain trước khi session được xem là hoàn tất. Run/finalization identity ngăn stale output từ session trước. Sample playback giữ timeline-faithful behavior: partial không nhìn thấy future audio và final không xuất hiện trước audio end.

## Measurements đã retired

Mọi số raw-final, punctuation-promotion, punctuated-final và total-latency trước đây đều đo bằng model bytes có trước clean rebuild. Chúng không còn là current performance evidence và không được dùng để ước lượng Android latency của Zipformer/VPCD mới.

Lần đo hợp lệ tiếp theo phải ghi cả hai canonical artifact checksums, provider placement và các ASR/punctuation timing fields riêng. Model-level QDC invocation result vẫn không thay thế app-level final-output measurement.
