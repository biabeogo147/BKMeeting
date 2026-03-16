# ASR Post-processing Design (Punctuation + Casing)

## Mục tiêu
- Bổ sung bước hậu xử lý sau `Zipformer + Beam Search` để cải thiện dấu câu và viết hoa đầu câu.
- Chạy trên **X token gần nhất** lấy từ output token ids của decoder.
- X được cấu hình trong `app/src/main/assets/asr_config.json` (`postProcess.windowTokenCount`).

## Luồng đề xuất
1. Audio pipeline không đổi: `WebRTC VAD -> LogMelFeatureExtractor -> Zipformer + Beam Search`.
2. Decoder trả `tokenIds` + `tokenTimeSteps`.
3. Post-processor lấy cửa sổ đuôi `X` token và áp dụng punctuation/casing model.
4. Ghép `head` (phần không sửa) + `tail` (đã được punctuate/case).

## Đặt code ở đâu trong module `asr`
- Tạo package mới: `com.navis.bkacs.asr.postprocess`.
- Thành phần chính:
  - `TextPostProcessor`: API xử lý text hậu kỳ (windowing, chuẩn hóa).
  - `PunctuationModelCatalog`: danh mục model để UI chọn.

## Cấu hình
Thêm node `postProcess` vào `asr_config.json`:
- `enabled`: bật/tắt hậu xử lý.
- `windowTokenCount`: số token đuôi dùng cho model punctuation/casing.
- Model được chọn từ dropdown UI, có thể đổi trong lúc app đang chạy.

## Tích hợp UI
- `activity_main.xml`: thêm spinner `spinner_punctuation_model` tương tự `spinner_model`.
- `MainActivity`: nạp danh sách model punctuation, lưu lựa chọn và push runtime vào engine khi người dùng đổi model.

## Model được cấu hình sẵn
- `dragonSwing/vibert-capu`
- `tourmii/vietnamese-punc-cap-denorm-v1`

## Ghi chú triển khai script/model
- Script convert/export model ONNX (nếu cần) nên đặt tại thư mục mới `scripts/postprocess/`.
- Artifact model runtime nên đặt theo `assets://postprocess/<model-name>` để đồng nhất với cấu hình.
