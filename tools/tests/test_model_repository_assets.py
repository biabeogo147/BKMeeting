import hashlib
import json
from pathlib import Path

import pytest

from tools.model_repository_assets import filter_repository, validate_repository


def _write_repository(root: Path) -> None:
    artifacts = []
    for model in ("zipformer", "vpcd"):
        for target, surface in (("cpu", "cpuCompat"), ("qnn-htp", "qnnOfficialArm64")):
            artifact_id = f"{model}__{target}"
            component = root / "artifacts" / model / target / "model.onnx"
            component.parent.mkdir(parents=True, exist_ok=True)
            component.write_bytes(f"{model}-{target}".encode())
            manifest = root / "manifests" / model / f"{target}.json"
            manifest.parent.mkdir(parents=True, exist_ok=True)
            manifest.write_text(
                json.dumps(
                    {
                        "schema_version": 2,
                        "artifact_id": artifact_id,
                        "components": [
                            {
                                "role": "encoder" if model == "zipformer" else "model",
                                "file": component.relative_to(root).as_posix(),
                                "checksum": hashlib.sha256(component.read_bytes()).hexdigest(),
                            }
                        ],
                    }
                ),
                encoding="utf-8",
            )
            artifacts.append(
                {
                    "model": model,
                    "configuration": "fp32-fixed-shape"
                    if target == "cpu"
                    else "aimet-int8-int16-encoder-matmul",
                    "artifact_id": artifact_id,
                    "manifest": manifest.relative_to(root).as_posix(),
                    "representation": "onnx" if target == "cpu" else "onnx-epcontext",
                    "execution_target": target,
                    "build_surfaces": [surface, "benchmark"],
                }
            )
    (root / "model-index.json").write_text(
        json.dumps({"schema_version": 1, "artifacts": artifacts}),
        encoding="utf-8",
    )


def test_filter_repository_keeps_only_requested_runtime_surface(tmp_path: Path) -> None:
    source = tmp_path / "source"
    source.mkdir()
    _write_repository(source)

    result = filter_repository(
        repository=source,
        destination=tmp_path / "cpu",
        surface="cpuCompat",
        enforce_canonical_contract=False,
    )

    payload = json.loads((result / "model-index.json").read_text(encoding="utf-8"))
    assert len(payload["artifacts"]) == 2
    assert {row["execution_target"] for row in payload["artifacts"]} == {"cpu"}
    assert not list(result.rglob("*.bin"))


def test_validate_repository_rejects_component_checksum_mismatch(tmp_path: Path) -> None:
    repository = tmp_path / "source"
    repository.mkdir()
    _write_repository(repository)
    component = next(repository.rglob("model.onnx"))
    component.write_bytes(b"tampered")

    with pytest.raises(ValueError, match="checksum"):
        validate_repository(repository, enforce_canonical_contract=False)
