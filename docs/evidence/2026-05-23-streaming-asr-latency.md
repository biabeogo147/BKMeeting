# Streaming ASR Latency — 2026-05-23

## Phạm vi

Evidence này chắt lọc các experiment về encoder output length, incremental partial decode, first-partial policy, partial coalescing và DSP buffer reuse trên CPU/emulator. Dataset nhỏ và host scheduling khiến số tuyệt đối chỉ có giá trị so sánh trong cùng harness.

## Kết quả bền vững

So sánh incremental decode đơn thuần với incremental decode + partial policy trên cùng metric schema:

| Metric median | Incremental only | Incremental + policy | Thay đổi |
|---|---:|---:|---:|
| `ttfpMs` | 476 | 192 | -59.66% |
| `finalMs` | 47,617 | 44,272 | -7.02% |
| `firstPartialTotalMs` | 271 | 107 | -60.52% |
| `partialTotalMsP95` | 633 | 358 | -43.44% |
| `decoderSessionRuns` | 4,288 | 1,720 | -59.89% |
| `joinerSessionRuns` | 4,288 | 2,132 | -50.28% |
| `decodeLoopMsTotal` | 6,629 | 3,358 | -49.34% |

Hai configurations đều có median 13 meaningful partials, 13 checkpoint resumes và 0 full-decode fallback. Kết luận: checkpoint reuse và partial policy mang lợi ích có ý nghĩa mà không làm mất partial output trên fixture.

Partial-decode coalescing chứng minh queue bound và latest-only semantics, nhưng kết quả mixed: p95 partial tốt hơn khoảng 14.23%, decoder runs giảm 6.14%, trong khi TTFP tăng 124.36%, final tăng 7.39% và meaningful partials giảm từ 14 xuống 2. Vì vậy implementation được giữ như capability nhưng default là `false`.

DSP/buffer cleanup giữ parity và giảm copy allocation, song không tạo latency win rõ ràng: TTFP giảm 4.79%, final giảm 1.14%, p95 partial tăng 2.47%, decode loop tăng 2.71%. Tối ưu này chạy vô điều kiện; không cần runtime toggle.

## Quyết định hiện hành

- `enableIncrementalPartialDecode=true`.
- `enablePartialDecodePolicy=true`.
- `enablePartialDecodeCoalescing=false`.
- `useEncoderOutputLength=false` vì output-length path chưa được chọn làm shipped default.
- Buffer/DSP reuse là implementation detail có parity tests, không phải configuration identity.

Không dùng số trong record này để công bố CPU–NPU speedup; chúng chỉ mô tả CPU streaming behavior.
