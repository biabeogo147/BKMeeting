# Bản ghi artifact model quantized hiện tại

**Mốc model truth:** clean rebuild được `quantized-viet-asr-model` ghi nhận ngày 2026-07-16.

Nguồn machine-readable có thẩm quyền là `<QUANTIZED_MODEL_ROOT>/docs/evidence/retained-artifacts.json`; bối cảnh chất lượng và host runtime chi tiết nằm tại `<QUANTIZED_MODEL_ROOT>/docs/evidence/2026-07-15-vlsp100-quantization-compile.md`. Bản ghi BKMeeting này chỉ dùng để đối chiếu các artifact đó với Android bytes đang được stage trong `modelassets`.

## Canonical upstream artifacts

| Trường | Zipformer | VPCD |
|---|---|---|
| Artifact ID | `zipformer__q-aimet-int8-int16-encoder-matmul__s-enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder` | `vpcd__q-aimet-int8-int16-encoder-matmul__s-src1x384-dec1x64__c-aihub-qnn-htp-model` |
| Compile input checksum | `af88f55d3a287d3059ca7813b515d20173387a6762aee9bbb1b668a73b041429` | `b44f5db3d1ad9054425c6965096e734778d4653a71f2cac4a0a946b91a5a2e19` |
| Compiled package checksum | `ff1572ca3be7758e552dab4dd0315ecfb4fe8cb954e14dddbaadd64bd450453b` | `6a6b8f0995812373c795dc35e17f88bf888744fc695d5586b5c3949d95c7863d` |
| Compiled ONNX checksum | `8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d` | `c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4` |
| Compile job | `jp1vnn07p` | `jgn71e3rp` |
| Target model | `mqep43d7m` | `mqpyjggoq` |
| Device/runtime | Samsung Galaxy S23 (Family), Qualcomm AI Runtime 2.45 | Samsung Galaxy S23 (Family), Qualcomm AI Runtime 2.45 |
| Hosted parity | transcript `5/5` | teacher-forced top-1 `5/5` |

### Graph và quality contract canonical

- Zipformer: AIMET MinMax, signed 8-bit weights, signed 16-bit activations, 278/278 encoder MatMul thuộc quantization scope; decoder/joiner giữ FP32 và chạy CPU. Local VLSP parity đạt 100/100; normalized character error rate là 7.183% và word error rate là 12.490% cho cả FP32 lẫn AIMET output.
- VPCD: fixed shape source `1×384`, decoder `1×64`; 96 encoder MatMul được quantize, còn 168 decoder MatMul và một language-model-head MatMul giữ nguyên. Local restored-output parity đạt 100/100, first-five top-1 agreement đạt 500/500, edit distance bằng 0 và không có early end/collapse.
- Các số local trên là parity/host measurements từ 100 VLSP records. Chúng không phải Android performance và không phải punctuation accuracy.

## Chênh lệch chính xác với Android staging

Các bundle trong BKMeeting `modelassets` hiện có trước clean rebuild và không được dùng làm evidence cho canonical artifacts ở trên.

| Component | Upstream hiện tại | Đang stage trong BKMeeting | Trạng thái |
|---|---|---|---|
| Zipformer artifact | AIMET INT8/INT16 encoder-MatMul, target `mqep43d7m`, ONNX `8568fdc6…` | encoder FP32 không quantize, target `mmd24d33q`, ONNX `61cdf620…` | stale; khác artifact ID, precision, target và bytes |
| VPCD artifact | target `mqpyjggoq`, ONNX `c2886b67…` | target `mnjd5v7xn`, ONNX `e3a317b5…` | stale; cùng semantic artifact family nhưng khác compiled bytes/target |

Hệ quả:

- strict/device runs trước đây của BKMeeting chỉ chứng minh Android QNN integration path, không chứng minh model bytes hiện tại;
- Android latency và app-output cũ không được gắn cho clean-rebuild artifacts;
- QDC benchmark hiện tại phải dùng payload được resolve từ upstream checksums trên, không dùng production `modelassets` directories;
- promotion vào production modelassets vẫn bị block cho tới khi Android bundle contract được materialize và revalidate mà không mất `bundle_manifest.json`, `io_contract.json`, external data hoặc fixtures.

## Hosted job IDs

Zipformer hosted validation jobs: `jpy7oynrp`, `jgo4l9m45`, `jgdzdm0l5`, `jgdzdm8l5`, `jgk92k4o5`.

VPCD hosted validation jobs: `j5w1y9ozg`, `jp1vo8xlp`, `jp49exll5`, `jp3wo4jz5`, `jgo4d1zd5`.

Một rebuild sau này chỉ supersede snapshot này khi upstream retained record thay đổi theo checksum.
