# VPCD Realtime Acceleration — 2026-05-25

## Bài học về artifact

Fixed shape `source=1×384`, `decoder=1×64` với AIMET INT8-weight/INT16-activation encoder-MatMul quantization là artifact family duy nhất trong experiment này hoàn tất host golden, AI Hub compile/live và Android materialization. Một lần rebuild sai đã reuse shape control lớn hơn; checksum/manifest preflight sau đó được bắt buộc để ngăn ghép evidence sai nguồn.

Retained provenance:

- compile job `jp8w9nxop`;
- target model `mnjd5v7xn`;
- live inference job `j5wmvklmg`;
- exact match `2/2`, normalized character error rate `0.0` trên pinned golden set nhỏ;
- host `session_init_ms=33,563.035`, median process `55,615.38 ms`, p95 `81,271.183 ms`;
- downloaded deployment ZIP `633,439,312` bytes, Android bundle `766,969,471` bytes, `model.bin` `755,929,088` bytes.

Các số host không đại diện NPU performance và golden set hai mẫu không đại diện production quality.

## Bài học về runtime strategy

Pure tail-window và overlap-chunk variants nhanh nhưng fail quality trên refreshed two-sample golden (`1/2`). `FAST_PROMOTE_THEN_REFINE` giữ final exact match `2/2`: phát candidate từ tail trước, rồi refine bằng full transcript trên cùng worker.

Trong local app smoke, fast tail 14 tokens cho:

- `punctuationPromotionMs=14,237` so với full-transcript fallback `86,969` ms, giảm khoảng 83.63%;
- `finalTotalMs=102,561` ms vì refine vẫn phải hoàn thành trước trạng thái cuối.

Trên cloud Snapdragon smoke cùng strategy:

- strict Zipformer và VPCD tests đều pass;
- `PUNCT_RUNTIME` ghi model QNN HTP, tokenizer CPU;
- `ASR_RUNTIME` trong artifact test ghi các sessions được cấu hình QNN HTP;
- `rawFinalVisibleMs=12,163`;
- `punctuatedFinalVisibleMs=16,746`;
- `punctuationPromotionMs=4,582`;
- `finalTotalMs=41,762`.

## Quyết định

- Current shipped punctuation strategy vẫn là quality-safe `FULL_TRANSCRIPT` theo `asr_config.json`; experiment strategy không được ngầm coi là default chỉ vì nhanh hơn.
- `FAST_PROMOTE_THEN_REFINE` là retained challenger đã qua fixture nhỏ và cloud smoke.
- Mọi quality-shortcut strategy fail golden bị loại dù latency tốt.
- Cần benchmark cùng device và dataset rộng hơn trước khi đổi deployment default.
