# Hợp nhất Model Engineering vào BKMeeting

**Status:** Active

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
- [ ] 6. Smoke CLI, đường dẫn, checksum và công cụ.
- [ ] 7. Rà soát diff, tên, dữ liệu nhạy cảm và đóng kế hoạch.

## Verification

Theo yêu cầu chỉ chạy smoke. Không chạy full pytest, Gradle, Docker build, inference, quantization, VLSP, AI Hub hoặc thiết bị.

## Rollback

Quay lại nhánh gốc hoặc đảo từng commit. Cách ly riêng dữ liệu đã sao chép theo danh sách SHA-256 cục bộ. Giữ nguyên nguồn.

- 1. Đã đối chiếu đủ 118 tệp từ git archive, gồm 12 tệp fixture.

- 2. Import từ src/model_engineering và CLI --help đã đạt trong speech2text.

- 3. 11 smoke tests CLI và đường dẫn đạt, gồm nguồn thiếu và VPCD cục bộ chưa đủ.

- 4. 13 JSON và 2 ZIP khớp SHA-256, Git bỏ qua toàn bộ. Danh sách tại model-engineering/build/migration-sha256.json.

- 5. Kiểm tra tài liệu và fixture đạt, 47 tệp Markdown, 0 cảnh báo. Đã giữ riêng hai kế hoạch benchmark trùng tên.
