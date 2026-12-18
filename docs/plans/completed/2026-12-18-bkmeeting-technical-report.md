# Báo cáo kỹ thuật BKMeeting

**Status:** Completed

**Goal:** Bàn giao LaTeX, PDF và nhật ký review cho đội kỹ thuật.

**Scope:** docs/report/ độc lập. Phân tích tĩnh tại 98dfdbb và bằng chứng đã lưu. Không chạy model, build Android hoặc gửi job.

## Options Considered

| Approach | Advantages | Trade-offs | Decision |
|---|---|---|---|
| Một tệp TeX | Dễ khởi tạo | Khó review từng chương | Rejected |
| Tách chương, style và dữ liệu | Truy vết từng thay đổi và dựng lại hình | Cần kiểm tra toàn bản sau khi ghép | Selected |

## Selected Approach

Dùng XeLaTeX, Biber và hình vector. Viết tuần tự, một reviewer độc lập cho mỗi chương, sửa và kiểm tra lại trước khi đóng chương.

## Expected Repository Changes

Nguồn LaTeX, thư mục hình, bảng, trích dẫn, review và hướng dẫn trong docs/report/. Bản PDF trong build/ ngoài Git.

## Canonical Docs To Update

docs/report/README.md mô tả quy trình dựng và nguồn. Không thay đổi runtime.

## Tasks

- [x] 0. Template và trang thử
- [x] 1. Kiểm kê nguồn, dữ liệu, code
- [x] 2. Chương 1
- [x] 3. Chương 2
- [x] 4. Chương 3
- [x] 5. Chương 4
- [x] 6. Chương 5
- [x] 7. Chương 6
- [x] 8. Chương 7
- [x] 9. Chương 8
- [x] 10. Build sạch, kiểm tra trang, link, số liệu và gói nguồn
- [x] 11. Đưa main.pdf ra docs/report/, xác minh SHA-256 và cập nhật hướng dẫn trước khi commit.

## Verification

Kiểm tra nguồn, Git permalink, log build, font, hình và nội dung theo chương. Đối chiếu SHA-256, JSON và tài liệu. Chỉ đóng khi đủ tám review và qua kiểm tra toàn bản.

## Progress Log
- 0. XeLaTeX dựng trang thử. Kiểm tra ảnh có font tiếng Việt, công thức và hình đúng.
- 1. Đã kiểm kê 12 JSON, báo cáo, source và thư mục model. Tra 9 nguồn bên ngoài. Chưa có căn cứ xác nhận chính xác revision của checkpoint.
- 2. Reviewer 1 kiểm tra 2 trang, sửa cách diễn đạt về ngày tháng, thuật ngữ và RQ.
- 3. Reviewer 2 duyệt 5 trang sau khi sửa nhãn, ký hiệu, thuật ngữ và thêm StableQuant.
- 4. Reviewer 3 xác nhận Hình 3.1 hết chồng nhãn và diễn giải luồng kết quả rõ.
- 5. Reviewer 4 đối chiếu 6 trang với hồ sơ compile. Đã sửa sơ đồ mask và kiểm tra lại trang 1, 3, 5.
- 6. Reviewer 5 kiểm tra lại sơ đồ gọi chốt đoạn, nhánh INT32 và ngắt dòng code. Đạt.
- 7. Reviewer 6 kiểm tra lại bảng dữ liệu, định nghĩa mẫu số và cách tính median. Đạt.
- 8. Reviewer 7 đối chiếu JSON và 8 trang, xác nhận chỉnh sửa phạm vi tính giờ và Hình 7.4.
- 9. Reviewer 8 đối chiếu RQ với chương 1 và 7, kiểm tra lại cả hai trang sau sửa.
- 10. Kiểm tra 49 trang, 18 hình, 31 bảng và 10 liên kết trích mã. Dựng lại từ ZIP và kiểm tra hai trang có thay đổi là bìa và chữ viết tắt.

## Completion

**Completion Status:** Completed

**Verification Evidence:**

- XeLaTeX và Biber dựng từ 44 file trong ZIP. Có đủ 14 tài liệu tham khảo, không thiếu glyph hoặc tràn lề trong log.
- python -B audit.py xác nhận thống kê 1.200 lượt đo và hai mẫu lệch trước và sau VPCD.
- Kiểm tra tài liệu và git diff --check đều đạt.

**Canonical Docs Updated:**

- docs/report/README.md và docs/report/reviews/README.md.

**Repository Update Notes:**

- 11. Bản docs/report/main.pdf có 49 trang và SHA-256 trùng bản dựng. Đã cập nhật README, chuẩn hóa xuống dòng LF và kiểm tra git diff --cached --check. ZIP và file tạm trong build/ nằm ngoài Git.
