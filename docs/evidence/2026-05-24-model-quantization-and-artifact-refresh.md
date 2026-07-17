# Model Quantization and Artifact Refresh — 2026-05-24

Record gốc đã thử nhiều experiment identities; chúng không còn là public contract. Current truth được khóa bằng artifact ID, component role và checksum.

## Current retained artifacts

### Zipformer

- Artifact ID: `zipformer__q-none-fp32-fp32-none__s-enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder`.
- AI Hub target model: `mmd24d33q`; Qualcomm AI Runtime 2.45.
- Encoder: FP32 `EPContext`, checksum `61cdf62007cfab5033a27af2b60520df95de4a84a5a835b3392a53e25d422b4a`, chạy QNN HTP.
- External context: checksum `bef1038e85eea1a16e7c75918e90b4c02ed333535c02d1086a155959660bdbf1`.
- Decoder và joiner: FP32 CPU, checksums lần lượt `511fa13d573d320513ede233f4c7ec37ffc7df5d0b3a73cb2fb136f553093846` và `11b3d8358551f4e13eaa95499e9ebb341319acf8918baaf6af18d7998a1397e4`.

### VPCD

- Artifact ID: `vpcd__q-aimet-int8-int16-encoder-matmul__s-src1x384-dec1x64__c-aihub-qnn-htp-model`.
- Compile job `jp8w9nxop`, live job `j5wmvklmg`, target model `mnjd5v7xn`; Qualcomm AI Runtime 2.45.
- Model: INT8 weights/INT16 activations for encoder MatMul scope, `EPContext` checksum `e3a317b50ed64894a3ad2ff7b76835557a883def7cae5b4abe87275d68e496aa`.
- External context checksum `a5937f57ae326df8ed9144f607a33062725fdc1b2481cae903bd6ca39fc8a862`.
- Tokenizer encode/decode và autoregressive loop là CPU support components.

## Kết luận còn hiệu lực

- Compile/live success không đủ để promote; Android strict placement và quality fixture vẫn bắt buộc.
- `EPContext` không CPU-loadable là expected deployment property, không phải artifact corruption.
- Component coverage phải đọc từ manifest; Zipformer hiện không phải quantized all-components model.
- Mọi experiment cũ không khớp current checksum/shape được xem là historical only và không dùng làm default/fallback identity.

Manifest trong `modelassets` là current Android source of truth; upstream evidence chi tiết thuộc `quantized-viet-asr-model`.
