"""Build model-specific ZIP64 Appium test packages."""

from __future__ import annotations

import json
import hashlib
import zipfile
from pathlib import Path


def build_test_package(
    *,
    model: str,
    payload_root: Path,
    source_root: Path,
    output_path: Path,
) -> Path:
    """Package Appium sources and one model payload into a QDC ZIP.

    Args:
        model: Canonical model family represented by the payload.
        payload_root: Directory containing `benchmark-manifest.json` and model bytes.
        source_root: Root containing requirements, tests, and the automation package.
        output_path: Destination ZIP64 path.

    Returns:
        Created Appium package path.

    Raises:
        ValueError: If the payload manifest does not match the requested model.
    """
    payload = Path(payload_root).resolve()
    source = Path(source_root).resolve()
    manifest_path = payload / "benchmark-manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    if manifest.get("model") != model:
        raise ValueError("Payload manifest model does not match package model")
    destination = Path(output_path).resolve()
    destination.parent.mkdir(parents=True, exist_ok=True)
    files = []
    for relative in (Path("requirements.txt"), Path("tests/test_model_benchmark.py")):
        files.append((source / relative, relative))
    for path in sorted((source / "qdc_benchmark").rglob("*.py")):
        files.append((path, path.relative_to(source)))
    for path in sorted(payload.rglob("*")):
        if path.is_file():
            files.append((path, Path("payload") / path.relative_to(payload)))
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
                    "schema_version": 1,
                    "model": model,
                    "artifact_id": manifest.get("artifact_id"),
                    "payload_manifest_checksum": hashlib.sha256(
                        manifest_path.read_bytes()
                    ).hexdigest(),
                    "payload_file_count": sum(1 for path in payload.rglob("*") if path.is_file()),
                },
                indent=2,
                sort_keys=True,
            )
            + "\n",
        )
    return destination
