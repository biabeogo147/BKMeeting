# Realtime Pipeline and Final Output — 2026-05-24

## Contract đã chứng minh

Final path được tách thành hai user-visible events:

1. `RawFinalResult` xuất hiện ngay sau ASR finalization.
2. punctuation chạy trên executor riêng và phát `FinalResult` nếu text được promote.

Mọi pending promotion future phải được đăng ký và drain trước khi session thực sự kết thúc. Run/finalization identity chặn stale result từ session cũ.

## Số đo retained

Trên CPU/emulator sample harness:

| Metric median | Incremental + policy | Async final punctuation |
|---|---:|---:|
| `ttfpMs` | 192 | 271 |
| `finalMs` | 44,272 | 43,572 |
| `firstPartialTotalMs` | 107 | 139 |
| `partialTotalMsP95` | 358 | 362 |
| `rawFinalVisibleMs` | không đo | 6,164 |
| `rawFinalTotalMs` | không đo | 2,777 |
| `punctuationPromotionMs` | không đo | 37,399 |
| `punctuatedFinalVisibleMs` | không đo | 43,572 |

Punctuation đã thay đổi output trên mọi run của fixture (`finalPromotionChangedTextCount=1`, no-op count bằng 0). Contract giúp raw transcript hiện sớm hơn nhiều, nhưng không làm punctuation rẻ hơn; VPCD vẫn là bottleneck chính.

## Quyết định hiện hành

- `enableAsynchronousFinalPunctuation=true` để UI không phải chờ punctuation mới thấy raw result.
- `finalMs` không được hiểu là ASR-only latency; dùng `rawFinalVisibleMs`, `rawFinalTotalMs` và `punctuationPromotionMs` khi phân tích.
- Sample timeline phải giống realtime: partial không nhìn trước audio tương lai và final không xuất trước audio end.
- Không coi việc tách executor là bằng chứng end-to-end latency win; quality và promotion latency vẫn cần đo độc lập.
