# BKMeeting Working Agreement

## Repository mission and boundary

BKMeeting sở hữu Android UI/runtime, model bundle staging, CPU/emulator verification, Qualcomm QNN packaging và physical-device evidence. `quantized-viet-asr-model` sở hữu model export, fixed-shape preparation, quantization, AI Hub compile và host-side artifact validation. Không nhân đôi model-research logic trong BKMeeting.

## Bắt đầu mọi tracked change bằng active plan

Read-only discovery, analysis và test run được miễn plan. Trước thay đổi tracked đầu tiên:

1. khảo sát read-only để xác định scope, owner docs và gates;
2. tạo `docs/plans/active/YYYY-MM-DD-descriptive-name.md` từ [template](docs/plans/TEMPLATE.md);
3. ghi ít nhất hai phương án khả thi, phương án chọn, trade-off và lý do loại từng phương án;
4. không sửa source/config/docs khác trước khi active plan tồn tại.

Plan phải được cập nhật ngay sau mỗi task đã có output và verification. Không tick trước. Blocker giữ plan ở `active/`. Khi tất cả code, docs và gates xanh, bổ sung closure evidence rồi chuyển nguyên file sang `docs/plans/completed/`.

## Naming contract

- Identifier mô tả trực tiếp behavior, model, engine, precision, shape, operator scope hoặc execution target.
- Không dùng số thứ tự experiment, tên notebook, rollout label hoặc đánh giá chủ quan làm public identity.
- Thuật ngữ kỹ thuật được viết đầy đủ lần đầu; code identifier giữ English.
- Breaking rename không giữ alias trừ khi requirement nêu rõ compatibility window.

## Code and documentation synchronization

- Mọi source change phải cập nhật ít nhất một canonical doc ngoài plan.
- Chỉ tạo canonical Markdown mới khi không có tài liệu hiện tại sở hữu chủ đề; thêm ngay vào [docs index](docs/README.md).
- `docs/plans/**` là ngoại lệ vận hành được tạo theo từng task nhưng không tính là canonical-doc update.
- Giữ `docs/report/**` độc lập; chỉ sửa khi task là report work.
- Dùng path tương đối hoặc placeholder `<BKMEETING_ROOT>`, `<QUANTIZED_MODEL_ROOT>`, `<ANDROID_SDK_ROOT>`; không track secret hay đường dẫn máy.
- Lệnh trong docs dùng Bash và chỉ hướng dẫn workflow đặc thù của project.

## Source documentation

Mỗi function/method viết tay cần comment/docstring phù hợp ngôn ngữ, mô tả mục đích, input, output và side effects có ý nghĩa. Comment giải thích semantics hoặc invariant, không lặp lại type hint/signature. Generated code, dependency, lambda và anonymous callback được loại trừ.

## Truth and validation rules

- Fresh test evidence thắng memory hoặc tài liệu cũ.
- Emulator chứng minh shared Android/UI/CPU logic, không chứng minh HTP.
- AI Hub compile chứng minh artifact target, không chứng minh live app.
- Snapdragon strict test mới chứng minh QNN HTP placement; app smoke chứng minh user flow.
- Artifact claim phải nêu checksum, representation, device/runtime và provider scope theo component.
- Không promote output rỗng/collapse hoặc run có CPU fallback như NPU result.

## Gate theo loại task

- Docs-only: docs integrity tests/check, naming/path/secret scan, `git diff --check`.
- CPU/shared runtime: focused unit tests, `testCpuCompatDebugUnitTest`, emulator smoke khi UI/lifecycle đổi.
- QNN/package: CPU gates, QNN unit/package verification, build và physical strict proof nếu provider/artifact đổi.
- Benchmark: schema/statistics/fake-device tests, slim APK inspection và physical smoke trước Automated Job.

Đọc [testing guide](docs/testing.md) để chọn gate cụ thể.

## Asset caveats

- `modelassets/` có thể chứa synchronized/generated model content; kiểm tra manifest/checksum trước khi sửa.
- `EPContext` + `model.bin` có thể không load trên host CPU nhưng vẫn là Android deployment input hợp lệ.
- Không ghép component từ hai compile outputs hoặc sửa manifest để che artifact mismatch.

## Onboarding order

1. [README.md](README.md)
2. [docs/README.md](docs/README.md)
3. [Getting started](docs/getting-started.md)
4. [Architecture](docs/architecture.md)
5. [Source-code guide](docs/source-code-guide.md)
6. Tài liệu chuyên môn được docs index chỉ dẫn theo vai trò.
