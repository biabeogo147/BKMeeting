# Hợp nhất Model Engineering vào BKMeeting

**Status:** Completed

**Goal:** Dùng chung repo cho Python và Android trên máy hiện tại.

**Scope:** Nhập mã, dữ liệu cục bộ, tài liệu. Giữ Android, thuật toán, artifact, repo nguồn và trạng thái parity 8/10. Không push.

## Options Considered

| Approach | Advantages | Trade-offs | Decision |
|---|---|---|---|
| Nhập phiên bản hiện tại | Một mốc nguồn dễ quản lý | Tra lịch sử ở repo cũ | Selected |
| Nhập lịch sử | Tra cứu trực tiếp | Phải rà soát toàn bộ commit cũ | Rejected |

## Selected Approach

Nhập bản aac57a146a5f1708927702e499141e12dc49cf78 trên nhánh riêng từ 60dfbc9. Dùng module độc lập và cây tài liệu chung.

## Expected Repository Changes

- model-engineering/ chứa package model_engineering, test, Docker và fixture. Giữ build/ ngoài Git.
- docs/ theo chủ đề. Giữ nguyên Gradle và modelassets/.

## Canonical Docs To Update

README.md, AGENTS.md, modelassets/README.md, docs/README.md, kiến trúc và hướng dẫn cho Android và Python.

## Tasks

- [x] 0. Hai nhánh main sạch, 118 file nguồn, hơn 190 GB trống. Không thu thập cache.
- [x] 1. Nhập phiên bản Python và đối chiếu danh sách tệp.
- [x] 2. Đồng bộ tên package, CLI, Docker và test.
- [x] 3. Sửa đường dẫn model và kiểm tra với cây giả.
- [x] 4. Sao chép dữ liệu chọn lọc và đối chiếu SHA-256.
- [x] 5. Hợp nhất tài liệu, quy tắc và kiểm tra liên kết.
- [x] 6. Smoke CLI, đường dẫn, checksum và công cụ.
- [x] 7. Rà soát diff, tên, dữ liệu nhạy cảm và đóng kế hoạch.

## Verification

Theo yêu cầu chỉ chạy smoke. Không chạy full pytest, Gradle, Docker build, inference, quantization, VLSP, AI Hub hoặc thiết bị.

## Rollback

Quay lại nhánh gốc hoặc đảo từng commit. Cách ly riêng dữ liệu đã sao chép theo danh sách SHA-256 cục bộ. Giữ nguyên nguồn.

## Progress Log

- 1. Đã đối chiếu đủ 118 tệp từ git archive, gồm 12 tệp fixture.

- 2. Import từ src/model_engineering và CLI --help đã đạt trong speech2text.

- 3. 11 smoke tests CLI và đường dẫn đạt, gồm nguồn thiếu và VPCD cục bộ chưa đủ.

- 4. 13 JSON và 2 ZIP khớp SHA-256, Git bỏ qua toàn bộ. Danh sách tại model-engineering/build/migration-sha256.json.

- 5. Kiểm tra tài liệu và fixture đạt, 47 tệp Markdown, 0 cảnh báo. Đã giữ riêng hai kế hoạch benchmark trùng tên.

- 6. 11 tests CLI và resolver, 2 tests đóng gói, 2 tests so sánh QDC đạt. Đã kiểm tra 4 artifact và đường dẫn FP32 thật của cả hai adapter, không chạy inference.

- 7. Kiểm tra diff từ 60dfbc9, tên cũ ngoài lịch sử, file lớn, thông tin nhạy cảm và đường dẫn máy đạt. Repo nguồn sạch, Android và Gradle giữ nguyên.

## Closure Evidence

**Completion Status:** Completed

**Verification Evidence**

- `python -m model_engineering --help` và 11 test CLI, source resolution đạt trong môi trường hiện tại với PYTHONPATH trỏ đến src của module.
- `python tools/model_repository_assets.py verify --repository modelassets/src/main/assets/model-repository` đạt. Hai adapter tìm thấy lần lượt 4 và 5 tệp FP32 thuộc kho này.
- Hai test công cụ model repository và hai test so sánh QDC đạt. Không tạo phiên thiết bị.
- Hai script trong tools/docs/ đạt. Kiểm tra Git và danh sách SHA-256 cục bộ đạt.

**Canonical Docs Updated**

README.md, AGENTS.md, modelassets/README.md, model-engineering/README.md và docs/ theo chủ đề.

**Repository Update Notes**

Kho Android hiện có dùng được cho smoke. Repo nguồn không có build/qdc-benchmark/payload/ với benchmark-manifest.json cho hai model. Muốn xuất lại kho từ đầu cần cấp đủ payload. Chưa xác minh xuất thật, build ứng dụng hoặc inference. Các kế hoạch nghiên cứu đang mở giữ nguyên trạng thái.
