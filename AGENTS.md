# BKMeeting Working Agreement

## Repository mission and boundary

BKMeeting sở hữu Android UI/runtime, model bundle staging, CPU/emulator verification, Qualcomm QNN packaging và physical-device evidence. `model-engineering` sở hữu model export, fixed-shape preparation, quantization, AI Hub compile và host-side artifact validation. Không nhân đôi logic nghiên cứu model trong Android.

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
- Dùng path tương đối hoặc placeholder `<BKMEETING_ROOT>`, `<MODEL_ENGINEERING_ROOT>`, `<ANDROID_SDK_ROOT>`; không track secret hay đường dẫn máy.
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

Đọc [testing guide](docs/android/testing.md) để chọn gate cụ thể.

## Asset caveats

- `modelassets/` có thể chứa synchronized/generated model content; kiểm tra manifest/checksum trước khi sửa.
- `EPContext` + `model.bin` có thể không load trên host CPU nhưng vẫn là Android deployment input hợp lệ.
- Không ghép component từ hai compile outputs hoặc sửa manifest để che artifact mismatch.

## Onboarding order

1. [README.md](README.md)
2. [docs/README.md](docs/README.md)
3. [Getting started](docs/getting-started.md)
4. [Architecture](docs/architecture.md)
5. [Source-code guide](docs/android/source-code-guide.md)
6. Tài liệu chuyên môn được docs index chỉ dẫn theo vai trò.

## Model Engineering

Chạy lệnh Python từ `model-engineering/`. Dùng chung kế hoạch ở `docs/plans/` tại gốc BKMeeting. Giữ các thay đổi ngoài phạm vi và không commit hoặc publish nếu chưa được phép. Ghi nhật ký tiến độ, kết quả, điều kiện gỡ chặn và các tài liệu đã cập nhật trong kế hoạch.

### Python Function Documentation Standard

Every handwritten function or method in `src/model_engineering/**` and `test/**` must have a Google-style English docstring. This includes nested functions, constructors, properties, protocol methods, test functions, and test helpers.

Generated code, dependencies, lambdas, and anonymous callbacks are excluded.

Each docstring must contain:

- a one-sentence summary that explains the function's purpose;
- `Args:` for every parameter except `self` and `cls` when inputs exist;
- `Returns:` for every function, including functions that return `None`;
- `Yields:` instead of `Returns:` for generators;
- `Raises:` only for exceptions that are part of the caller-visible contract.

Describe semantics, side effects, units, accepted forms, and invariants. Do not merely repeat type annotations or narrate the implementation line by line.

Example:

```python
def resolve_recipe(model: str, configuration: str) -> RecipeSpec:
    """Resolve the canonical pipeline recipe for a model configuration.

    Args:
        model: Canonical model family name.
        configuration: Requested precision, shape, scope, and execution configuration.

    Returns:
        The validated recipe used by all pipeline stages.

    Raises:
        ValueError: If the model or configuration is unsupported.
    """
```

### Descriptive Naming Contract

Public and internal identifiers must describe observable technical properties: model family, quantization engine, weight and activation precision, fixed input shape, operator scope, or execution target. Write a technical abbreviation in full on first use in prose.

Do not use notebook names, numbered experiment labels, chronological stage labels, subjective quality labels, or deployment-campaign terminology as model identity. Do not preserve aliases for removed identities. Use `configuration` for recipe and command-line selection. Name intermediate values by state or role, such as `prepared_components`, `quantized_components`, `validated_components`, and `compiled_components`; name booleans by the condition they represent.

### Verification Discipline

Use the repository's configured Python environment for verification. Documentation should describe project-specific contracts and commands, not environment activation or interpreter-discovery steps.

Match verification to the changed surface, then run all gates named by the active plan. Fresh command output is required before claiming success. At minimum, source changes require focused tests, full pytest, `compileall src`, and `git diff --check`; model or artifact changes also require the graph, checksum, packaging, AI Hub, and Android gates defined by the canonical operations documentation.

Do not infer NPU success from filenames, manifests alone, or CPU execution. Preserve component-level precision, quantization scope, execution target, checksum, and provenance truth.
