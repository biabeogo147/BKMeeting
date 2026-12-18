# Quy tắc biên tập báo cáo BKMeeting

Áp dụng cho chương, phụ lục, bảng, hình, chú thích và phần tóm tắt. Đọc [từ điển](DICTIONARY.md) trước khi viết. Giữ nguyên Abstract tiếng Anh, tên tài liệu gốc và mã nguồn.

## Viết để người đọc kiểm tra được

- Viết tiếng Việt, câu ngắn, mỗi đoạn giải quyết một câu hỏi. Nêu chủ thể thực hiện, dữ liệu vào, kết quả và điều kiện áp dụng. Đặt kết luận gần số liệu hoặc đoạn mã hỗ trợ.
- Dùng tiếng Việt cho lời giải thích. Giữ nguyên thuật ngữ tiếng Anh phổ biến trong ngành khi cần độ chính xác. Lần đầu ghi đầy đủ tên và chữ viết tắt, kèm một câu giải thích vai trò bằng tiếng Việt. Không dịch sát chữ hoặc tự đặt thuật ngữ, tên viết tắt hay tên kiến trúc.
- Nếu từ chưa có trong từ điển, kiểm tra tài liệu chính thức, bài báo gốc hoặc mã dự án. Chỉ thêm khi xác định được nghĩa và cách dùng phổ biến. Với tên riêng trong dự án, ghi rõ phạm vi và dẫn đến nơi định nghĩa. Khi thiếu căn cứ, mô tả hành vi bằng câu thông thường.
- Mỗi khái niệm dùng một cách gọi trong bài, hình và bảng. Phân biệt tên lớp, tên file, cờ cấu hình và chuỗi giao diện bằng chữ đơn cách. Không sửa chính tả trong trích đoạn gốc.
- Ghi phiên bản, thiết bị, tập mẫu, đơn vị, số lần đo và đối chứng cho kết quả. Dùng dấu phẩy thập phân, dấu chấm tách hàng nghìn trong tiếng Việt. Giữ định dạng gốc trong code, JSON và Abstract. Nêu rõ đâu là quan sát, giả thuyết và đề xuất.

## Chọn hình thức trình bày trước khi viết đoạn văn

| Câu hỏi của người đọc | Ưu tiên | Phần giải thích đi kèm |
|---|---|---|
| Dữ liệu đi đâu, ai gọi ai, nhánh nào được chọn? | Sơ đồ draw.io | Điều kiện rẽ nhánh và ngoại lệ |
| Cấu hình nào khác nhau, bước nào chạy ở đâu? | Bảng | Lý do chọn và ảnh hưởng |
| Kết quả biến thiên thế nào? | Biểu đồ từ dữ liệu gốc | Phạm vi đo, cách tính và giới hạn |
| Điều kiện nào trong code quyết định kết quả? | Trích đoạn ngắn có liên kết | Đầu vào, điều kiện, tác động và trường hợp biên |
| Vì sao có kết quả này? | Đoạn giải thích | Căn cứ và điều còn thiếu |

Ở mỗi mục, kiểm tra xem người đọc có phải tự vẽ lại luồng hoặc tự ghép các giá trị từ nhiều câu không. Nếu có, thêm sơ đồ hoặc bảng ngay tại đó. Mỗi hình cần trả lời một câu hỏi. Dùng tiêu đề và chú thích tiếng Việt đủ rõ khi đọc riêng. Không chép lại từng ô thành văn xuôi.

## Sơ đồ draw.io

1. Thiết kế bằng các đối tượng chỉnh sửa được trong draw.io. Lưu `diagrams/<tên>.drawio` và bản PDF vector cùng tên, cắt theo nội dung. Không dùng ảnh chụp hoặc nhúng một ảnh phẳng làm nguồn. Đặt nhãn bằng tiếng Việt, giữ tên sản phẩm, toán tử và định danh gốc. Dùng `\diagram{tên}{chú thích}` trong LaTeX.
2. Chọn một hướng đọc chính. Với sequence diagram, thời gian đi xuống. Đặt tác nhân theo thứ tự trao đổi. Đưa nhánh quay lại ra mép ngoài. Dùng mũi tên thể hiện chiều gọi hoặc chiều dữ liệu và ghi rõ đang biểu diễn loại nào.
3. Căn các khối theo lưới, chừa khoảng trống cho đầu mũi tên và nhãn. Không đè chữ, cắt dấu tiếng Việt, đi xuyên khối hoặc đặt nhãn lên đường nối. Đổi vị trí khối trước khi thêm đoạn gấp. Giảm giao cắt đến mức thấp nhất. Tách hình nếu phải thu nhỏ chữ để vừa trang.
4. Xem lại PDF ở kích thước đọc thông thường và thang xám. Che phần diễn giải, thử chỉ ra điểm bắt đầu, kết quả, điều kiện từng nhánh và hướng quay lại. Kiểm tra thêm ở mức phóng lớn. Nếu hai hướng có thể bị nhầm, sửa và xuất lại. Màu chỉ hỗ trợ, hình vẫn phải đọc được khi in đen trắng.
5. Biểu đồ thống kê có trục, phân phối hoặc tỷ lệ theo dữ liệu giữ nguồn tính toán để có thể đối chiếu. Không vẽ tay lại số liệu trong draw.io.

## Dẫn mã và review

- Chọn đoạn ngắn nhất vẫn chứa điều kiện quyết định. Dùng file trong `snippets/`, trích nguyên văn, liên kết đến commit cố định, đường dẫn và phạm vi dòng. Không dùng liên kết trôi theo nhánh main.
- Ví dụ ở mục về kho mô hình, giải thích khi nào `ensureChecksummedCopy` bỏ qua sao chép. SHA-256 khớp cho biết nội dung tệp đúng với manifest. Muốn xác nhận thực thi trên HTP cần thêm bằng chứng từ lúc chạy.
- Trước khi bàn giao, một reviewer riêng cho từng chương đọc cả PDF và nguồn. Ghi vào [nhật ký](reviews/README.md) vị trí, vấn đề, cách sửa và kết quả kiểm tra lại. Với số liệu, phân biệt bản chép lời chuẩn với kết quả CPU và thời gian gọi mô hình với thời gian người dùng chờ.
- Dựng lại PDF, kiểm tra mục lục, liên kết, trang tràn, font, hình và bảng. Cập nhật đồng thời nguồn draw.io, bản xuất và main.pdf.
