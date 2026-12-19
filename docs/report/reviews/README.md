# Nhật ký review BKMeeting

Mỗi chương được một reviewer riêng đọc từ bản render. Số trang dưới đây tính riêng trong chương. Sau khi sửa, cùng reviewer kiểm tra lại phần thay đổi.

| Chương | Phát hiện và cách xử lý | Kiểm tra lại |
| --- | --- | --- |
| 1 | Chưa có nhãn để kết luận năm nào đúng. Đổi ví dụ sang hai cách ghi năm khác nhau, giới thiệu FP32, QNN và làm rõ ba câu hỏi. | Đọc lại hai trang, làm rõ RQ3 ở cả hai bước. |
| 2 | Nhãn bước 10 ms gần đường lưới. Thêm nền trắng, làm rõ điều kiện EOS, ký hiệu t, u, k, FFT, AIMET, WER và bổ sung StableQuant. | Đọc lại năm trang, nhãn và công thức rõ. |
| 3 | Nhánh Gradle và Appium đi qua nhãn. Dời đường nối ở Hình 3.1, phân biệt các sự kiện văn bản và chỉnh trích dẫn dòng 114–116. | Trang 2–3 không còn giao cắt nhãn. |
| 4 | Thứ tự xử lý mask dễ gây hiểu nhầm. Sửa Hình 4.2, cách diễn đạt lỗi job, tên hàm và zero_name. | Đối chiếu hồ sơ compile và đọc lại trang 1, 3, 5. |
| 5 | Chiều gọi finalizeSegment() trong Hình 5.1 chưa đúng. Sửa chiều gọi, thêm token trả về, mở rộng trích đoạn 51–61 để thấy nhánh INT32 và sửa ngắt dòng. | Kiểm tra lại trang 2–4, sơ đồ và code rõ. |
| 6 | Thiếu số mẫu hosted và cách tổng hợp bộ nhớ. Thêm năm mẫu mỗi model, giải thích chỉ số j trong WER và median của ba tiến trình. | Kiểm tra lại trang 1–3 và mẫu số. |
| 7 | Tổng thời gian instrumentation bao gồm chờ phát audio. Sửa phạm vi tính giờ và đổi nhãn Hình 7.4 thành tìm token đầu tiên khác nhau. | Đối chiếu 12 JSON và ba file ứng dụng, đọc lại trang 6–8. |
| 8 | Cần nêu rõ thời gian sau warm-up và loại dữ liệu cần bổ sung. Sửa mục 8.1 và Bảng 8.2. | So với chương 1 và 7, kiểm tra lại hai trang. |

Bước cuối kiểm tra trang ghép, mục lục, danh mục hình và bảng, font, liên kết mã nguồn và khả năng dựng PDF từ gói nguồn. Review tập trung vào tài liệu và bằng chứng lưu sẵn. Không chạy lại mô hình.

## Cập nhật sơ đồ và thuật ngữ

Đã kiểm tra 15 sơ đồ ở thang xám và xem lại 49 trang sau khi ghép. Hình 8.1 thể hiện hai mẫu khác CPU trước và sau VPCD. Các liên kết tới 10 đoạn mã giữ nguyên. Nguồn draw.io được tạo trực tiếp bằng XML, bản PDF vector được dựng từ các đối tượng trong XML. Chưa kiểm tra giao diện trình soạn thảo draw.io trên máy này.


## Tập I · Review bản 1.1

Mỗi chương có một reviewer riêng. Các reviewer đã đọc ảnh PDF và kiểm tra lại các trang được sửa.

| Chương | Vấn đề và kết quả |
|---|---|
| R01 | Chú thích Bảng 1.1 nay phân biệt đối chứng từng phép so sánh. |
| R02 | Đã ghi rõ INT16 có dấu trong cấu hình đã chọn, đối chiếu hồ sơ 15/07. |
| R03 | Kiểm tra hướng dữ liệu và mã sao chép tệp. Tăng độ rõ trích đoạn. |
| R04 | Hình 4.1 đã phân biệt đối chiếu hai recipe với thứ tự thực hiện. |
| R05 | Ghi điều kiện cập nhật giao diện, chỉnh khung lưu ý và rút gọn giải thích beam size. |
| R06 | Kiểm tra đúng 10 ID riêng biệt trong từng tệp trước khi ghép. Thay đoạn lặp bằng cách kiểm toán. |
| R07 | Đồng bộ dấu phân cách hàng nghìn ở Hình 7.3. Tăng độ tương phản mã. |
| R08 | Phân biệt CPU đối chứng với nhãn WER, CER. Đã kiểm tra bảng tra cứu Phụ lục F. |
