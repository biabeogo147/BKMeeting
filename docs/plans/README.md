# Implementation Plans

Plans là execution record, không phải canonical current-state docs.

- `active/`: công việc đang thực hiện hoặc đang block.
- `completed/`: plan đã đạt mọi task, docs và verification gate.
- `TEMPLATE.md`: contract bắt buộc cho plan mới.

Workflow:

```text
read-only discovery → active plan → implementation + progress updates
→ canonical docs + verification → closure evidence → completed plan
```

Không tick task trước khi output và gate của task đạt. Không chuyển plan lỗi validation sang completed. Git history là nơi truy xuất raw historical plans đã bị loại khỏi maintained tree.
