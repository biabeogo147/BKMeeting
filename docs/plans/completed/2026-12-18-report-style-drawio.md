# Thống nhất cách viết và sơ đồ BKMeeting

**Status:** Completed

**Goal:** Chuẩn hóa cách viết tiếng Việt, thuật ngữ, sơ đồ và dẫn mã trong báo cáo.

**Scope:** docs/report, gồm nguồn LaTeX và PDF. Giữ nguyên kết quả đo.

## Options Considered

| Approach | Advantages | Trade-offs | Decision |
|---|---|---|---|
| Chỉ áp dụng cho chương mới | Ít thay đổi | Hai bộ quy ước tồn tại song song | Rejected |
| Áp dụng ngay vào báo cáo | Quy tắc có ví dụ thực, sơ đồ sửa được | Cần kiểm tra lại bố cục PDF | Selected |

## Selected Approach

Lưu sơ đồ gốc dạng draw.io cùng PDF vector. Giữ biểu đồ định lượng sinh từ dữ liệu. Quy tắc nằm ngay trong thư mục báo cáo.

## Expected Repository Changes

Nguồn sơ đồ, quy chuẩn, từ điển, chương và PDF trong docs/report.

## Canonical Docs To Update

docs/report/README.md dẫn tới quy tắc và từ điển cho người biên tập.

## Tasks

- [x] 1. Tạo và kiểm tra quy tắc, từ điển và liên kết.
- [x] 2. Chuyển sơ đồ, bổ sung hình hoặc bảng và kiểm tra nguồn.
- [x] 3. Kiểm tra bản dựng, số liệu, liên kết và bố cục rồi đóng kế hoạch.

## Verification Gates

Đọc XML, xem PDF đã render, kiểm tra log XeLaTeX và Biber, kiểm tra git diff --check và pwsh -File tools/docs/check-docs-integrity.ps1.

## Progress Log

- 2026-12-18. Tạo kế hoạch sau khi kiểm kê hình và tài liệu.
- Đã kiểm tra liên kết trong AGENTS.md, DICTIONARY.md và README.md.
- Đã đọc 15 XML và kiểm tra các bản vector ở thang xám. Đổi 14 sơ đồ và thêm một sơ đồ đối chiếu trong chương 8. Bốn biểu đồ định lượng giữ nguyên nguồn dữ liệu.
- Đã kiểm tra 49 trang, 19 hình, 31 bảng, 10 liên kết mã và ZIP gồm 76 file.

## Completion

**Completion Status:** Completed

**Verification Evidence:** audit.py, XeLaTeX, Biber, git diff --check và check-docs-integrity.ps1 đều đạt. Chưa thử mở bằng ứng dụng draw.io.

**Canonical Docs Updated:** docs/report/README.md, AGENTS.md và DICTIONARY.md.

**Repository Update Notes:** Nguồn sơ đồ nằm trong docs/report/diagrams. Giữ các phép đo hiện có.
