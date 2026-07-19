"""Build model-specific ZIP64 Appium test packages."""

from __future__ import annotations

import json
import hashlib
import sys
import tempfile
import zipfile
from pathlib import Path

_TOOLS_ROOT = Path(__file__).resolve().parents[2]
if str(_TOOLS_ROOT) not in sys.path:
    sys.path.insert(0, str(_TOOLS_ROOT))

from model_repository_assets import filter_repository


def build_test_package(
    *,
    model: str,
    model_repository_root: Path,
    source_root: Path,
    output_path: Path,
    enforce_canonical_contract: bool = True,
) -> Path:
    """Package Appium sources and one model repository view into a QDC ZIP.

    Args:
        model: Canonical model family selected from the repository.
        model_repository_root: Complete canonical model repository.
        source_root: Root containing requirements, tests, and the automation package.
        output_path: Destination ZIP64 path.
        enforce_canonical_contract: Whether to require promoted artifact identities.

    Returns:
        Created Appium package path.

    Raises:
        ValueError: If the repository cannot resolve both canonical benchmark artifacts.
    """
    source = Path(source_root).resolve()
    destination = Path(output_path).resolve()
    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temporary:
        filtered_repository = filter_repository(
            repository=Path(model_repository_root),
            destination=Path(temporary) / "model-repository",
            surface="benchmark",
            model=model,
            enforce_canonical_contract=enforce_canonical_contract,
        )
        index_path = filtered_repository / "model-index.json"
        index = json.loads(index_path.read_text(encoding="utf-8"))
        files = []
        for relative in (Path("requirements.txt"), Path("tests/test_model_benchmark.py")):
            files.append((source / relative, relative))
        for path in sorted((source / "qdc_benchmark").rglob("*.py")):
            files.append((path, path.relative_to(source)))
        for path in sorted(filtered_repository.rglob("*")):
            if path.is_file():
                files.append(
                    (path, Path("model-repository") / path.relative_to(filtered_repository))
                )
        with zipfile.ZipFile(destination, "w", allowZip64=True) as archive:
            for path, relative in files:
                compression = (
                    zipfile.ZIP_STORED
                    if path.suffix.lower() in {".onnx", ".bin", ".data", ".npz"}
                    else zipfile.ZIP_DEFLATED
                )
                archive.write(path, relative.as_posix(), compress_type=compression)
            archive.writestr(
                "package-manifest.json",
                json.dumps(
                    {
                        "schema_version": 2,
                        "model": model,
                        "artifact_ids": sorted(
                            descriptor["artifact_id"] for descriptor in index["artifacts"]
                        ),
                        "model_repository_index_checksum": hashlib.sha256(
                            index_path.read_bytes()
                        ).hexdigest(),
                        "model_repository_file_count": sum(
                            1 for path in filtered_repository.rglob("*") if path.is_file()
                        ),
                    },
                    indent=2,
                    sort_keys=True,
                )
                + "\n",
            )
    return destination
