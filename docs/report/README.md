# BKMeeting · Technical Report

Báo cáo tiếng Việt với Abstract tiếng Anh. Mã nguồn tham chiếu tại commit 98dfdbb53c7e3771b96f329345878efae915bdf6. Hồ sơ đo tháng 7/2026 được phân tích lại vào tháng 12/2026.

[Đọc báo cáo PDF](main.pdf)

## Dựng PDF

Dùng TeX Live 2025 đầy đủ với XeLaTeX, Biber, TikZ, PGFPlots và TeX Gyre. Mở Bash tại thư mục chứa main.tex.

```bash
mkdir -p build
xelatex -halt-on-error -output-directory=build main.tex
biber --output-directory build build/main.bcf
xelatex -halt-on-error -output-directory=build main.tex
xelatex -halt-on-error -output-directory=build main.tex
```

Sau khi kiểm tra bản dựng trong `build/main.pdf`, dùng `cp build/main.pdf main.pdf` để cập nhật bản PDF trong Git. Không cần chạy ứng dụng hoặc tải model.

## Chỉnh sửa

Đọc [quy tắc biên tập](AGENTS.md) và [từ điển](DICTIONARY.md) trước khi sửa nội dung.

- [main.tex](main.tex) ghép bìa, phần đầu, tám chương, tài liệu tham khảo và năm phụ lục.
- [style/base.tex](style/base.tex) quy định font, lề, màu, bảng và hình. Sơ đồ trong diagrams/ có nguồn draw.io và bản xuất PDF cùng tên. Khi sửa bằng draw.io, xuất PDF với Crop, giữ cùng tỷ lệ và kiểm tra bản ghép.
- [figures/ecdf.tex](figures/ecdf.tex) dùng bốn file .dat có hai cột thời gian (ms) và tỷ lệ tích lũy (%).
- snippets/ chứa trích đoạn Python và Java cùng liên kết về đúng dòng trong Git. Khi cập nhật phiên bản, đối chiếu lại cả nội dung và số dòng.
- [references.bib](references.bib) lưu nguồn tham khảo. [Nhật ký review](reviews/README.md) ghi các điểm đã sửa theo chương.

## Kiểm tra dữ liệu tùy chọn

Chỉ dùng trong repo có dữ liệu cục bộ liệt kê ở Phụ lục C. Chạy `python -B audit.py` từ docs/report để kiểm tra JSON, in thống kê và tạo lại bốn file .dat. Không dùng Python với tùy chọn -O vì script sử dụng assert. Gói LaTeX không chứa audio, model, APK hoặc JSON thô.

Thống kê về thời gian trên thiết bị dùng 12 JSON. Việc so chuỗi ứng dụng dùng ba file kết quả riêng. Số liệu VLSP và hosted lấy từ hồ sơ trong docs/evidence. Chưa xác nhận chính xác revision của checkpoint và chưa có đủ payload để tái tạo kho Android.


Tập I phiên bản 1.1 có Phụ lục F để tra cứu Tập II. Bản dựng riêng dùng bản sao style/handbook.tex. Dùng [từ điển biên tập](DICTIONARY.md) để tra cách diễn đạt của dự án. Từ điển chung do docs/shared/scripts/sync.py sinh tại repo cha.
