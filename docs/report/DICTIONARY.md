# Từ điển biên tập BKMeeting

Cột đầu là cách viết trong lời văn và hình. Giữ nguyên định danh trong mã, tên sản phẩm và nhãn giao diện. Cột cuối chỉ ra nơi kiểm tra nghĩa trong báo cáo hoặc mã dự án.

| Cách viết | Nghĩa và giới hạn | Đối chiếu |
|---|---|---|
| mô hình | Dùng trong lời văn. Giữ nguyên tên thư mục `model-engineering`. | Chương 3 |
| âm thanh, bản ghi | Dùng “âm thanh” cho tín hiệu, “bản ghi” cho một mẫu hoàn chỉnh. | Chương 1 |
| Automatic Speech Recognition (ASR) | Nhận dạng tiếng nói thành văn bản. | Chương 2 |
| Voice Activity Detection (VAD) | Phát hiện khoảng có tiếng nói. Không suy ra danh tính người nói. | [processFrame](snippets/vad.tex) |
| frame | Đơn vị theo thời gian. Nêu rõ frame âm thanh, đặc trưng hay đầu ra encoder. | Chương 2 |
| log-Mel | Đặc trưng phổ trên thang Mel sau khi lấy log. | Chương 2 |
| Zipformer | Tên mô hình nhận dạng đang xét. Khi chỉ đo encoder, ghi “encoder Zipformer”. | Chương 7 |
| encoder, decoder, joiner | Ba thành phần trong mô hình nhận dạng. Nêu rõ decoder thuộc Zipformer hay VPCD. | Chương 2 |
| token, blank, EOS | Token là đơn vị của chuỗi. Blank trong Transducer và end of sequence (EOS) trong VPCD có vai trò khác nhau. | Chương 2 |
| beam search, beam size | Thuật toán tìm kiếm và số giả thuyết giữ lại. | Chương 5 |
| VPCD | Tên mô hình khôi phục dấu câu, chữ hoa và cách viết số trong dự án. Không suy đoán tên đầy đủ hoặc phiên bản checkpoint. | Chương 2 |
| văn bản tạm, bản thô, văn bản sau VPCD | Phân biệt kết quả tạm với hai trường đã chốt `raw_text` và `final_text`. | Chương 5 và 7 |
| lượng tử hóa | Cách viết thống nhất cho quá trình thay đổi độ chính xác biểu diễn số. Giữ nguyên tên API. | Chương 4 |
| calibration | Bước dùng dữ liệu để xác định tham số lượng tử hóa. Tách khỏi tập đánh giá. | Chương 4 |
| tensor, shape, padding | Dữ liệu nhiều chiều, kích thước các chiều và phần bổ sung để đạt kích thước yêu cầu. | [Chuẩn bị đầu vào](snippets/pad.tex) |
| ONNX Runtime (ORT), Execution Provider (EP) | Phân biệt môi trường thực thi với thành phần nhận phần đồ thị. | Chương 2 |
| QNN, HTP, NPU | QNN là giao diện của Qualcomm, HTP là đích thực thi cụ thể, NPU chỉ loại phần cứng. Không dùng thay nhau. | Chương 5 |
| FP32, INT8, INT16, INT32 | Giữ nguyên chữ hoa, ghi rõ phép toán và tensor liên quan. | Chương 4 |
| manifest, checksum | Tệp mô tả và giá trị kiểm tra nội dung. Ghi rõ đối tượng khi dẫn SHA-256. | [Kho mô hình](snippets/cache.tex) |
| benchmark, warm-up | Phép đo có kiểm soát và các lượt chuẩn bị trước khi tính giờ. | [Đo thời gian](snippets/timer.tex) |
| trung vị, p95 | Trung vị chia đôi dãy đã sắp xếp. p95 lấy theo quy tắc ở chương 6. Ghi số quan sát. | Phụ lục D |
| tỷ số tăng tốc | Thời gian đối chứng chia cho thời gian cấu hình được so sánh. Không nhầm với phần trăm giảm. | Chương 6 |
| Proportional Set Size (PSS) | Bộ nhớ tiến trình có tính phần dùng chung theo tỷ lệ. Ghi thời điểm đo và KiB. | Chương 6 |
| Word Error Rate (WER), Character Error Rate (CER) | Tỷ lệ lỗi theo từ và ký tự, cần bản chép lời chuẩn và quy tắc chuẩn hóa. | [Chuẩn hóa](snippets/norm.tex) |
| tỷ lệ khớp | Số mẫu giống đối chứng trên tổng số mẫu so sánh. Ghi rõ trường và đối chứng. Không gọi 8/10 khớp CPU là độ chính xác 80%. | Chương 7 |
