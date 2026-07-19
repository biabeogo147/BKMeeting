"""Validate and filter the canonical Android model repository for Gradle surfaces."""

from __future__ import annotations

import argparse
import hashlib
import json
import shutil
from pathlib import Path
from typing import Any


CANONICAL_ARTIFACT_IDS = {
    "zipformer__q-none-fp32-fp32-none__s-enc1x2009x80-dec1x2-join1x512__c-none-cpu-none",
    "zipformer__q-aimet-int8-int16-encoder-matmul__s-enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder",
    "vpcd__q-none-fp32-fp32-none__s-src1x384-dec1x64__c-none-cpu-none",
    "vpcd__q-aimet-int8-int16-encoder-matmul__s-src1x384-dec1x64__c-aihub-qnn-htp-model",
}
COMPILED_ONNX_CHECKSUMS = {
    "zipformer": "8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d",
    "vpcd": "c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4",
}


def validate_repository(
    repository: Path,
    *,
    enforce_canonical_contract: bool = True,
) -> dict[str, Any]:
    """Validate index, manifests, component paths, and checksums.

    Args:
        repository: Model repository root containing ``model-index.json``.
        enforce_canonical_contract: Whether to require the four promoted identities
            and retained compiled checksums.

    Returns:
        Parsed validated model index.

    Raises:
        FileNotFoundError: If an indexed file is missing.
        ValueError: If identity, path, provider, or checksum truth differs.
    """
    root = Path(repository).resolve()
    index_path = root / "model-index.json"
    if not index_path.is_file():
        raise FileNotFoundError(index_path)
    index = json.loads(index_path.read_text(encoding="utf-8"))
    if index.get("schema_version") != 1:
        raise ValueError("Unsupported model-index schema")
    artifacts = list(index.get("artifacts", []))
    if enforce_canonical_contract:
        identities = {str(row.get("artifact_id", "")) for row in artifacts}
        if identities != CANONICAL_ARTIFACT_IDS:
            raise ValueError("Model index does not contain exactly four canonical artifacts")
    for descriptor in artifacts:
        manifest_path = _resolve_relative(root, descriptor["manifest"])
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        if manifest.get("schema_version") != 2:
            raise ValueError("Unsupported manifest-v2 schema")
        if manifest.get("artifact_id") != descriptor.get("artifact_id"):
            raise ValueError("Model index and manifest artifact IDs differ")
        roles: set[str] = set()
        for component in manifest.get("components", []):
            role = str(component.get("role", ""))
            if not role or role in roles:
                raise ValueError(f"Invalid or duplicate component role: {role!r}")
            roles.add(role)
            source = _resolve_relative(root, component["file"])
            actual = _sha256(source)
            if actual != component.get("checksum"):
                raise ValueError(f"Component checksum mismatch for {role!r}")
            if (
                enforce_canonical_contract
                and descriptor.get("execution_target") == "qnn-htp"
                and role in {"encoder", "model"}
                and actual != COMPILED_ONNX_CHECKSUMS[descriptor["model"]]
            ):
                raise ValueError("Compiled ONNX checksum differs from retained evidence")
    return index


def filter_repository(
    *,
    repository: Path,
    destination: Path,
    surface: str,
    model: str | None = None,
    enforce_canonical_contract: bool = True,
) -> Path:
    """Create an atomic repository view containing the selected model artifacts.

    Args:
        repository: Complete canonical repository root.
        destination: Generated runtime-surface repository root.
        surface: Android surface declared in index build surfaces.
        model: Optional model family used to create a model-specific benchmark view.
        enforce_canonical_contract: Whether to enforce promoted production IDs.

    Returns:
        Promoted filtered repository path.

    Raises:
        ValueError: If the surface does not resolve the required artifacts.
    """
    source_root = Path(repository).resolve()
    index = validate_repository(
        source_root,
        enforce_canonical_contract=enforce_canonical_contract,
    )
    selected = [
        row
        for row in index["artifacts"]
        if surface in set(row.get("build_surfaces", []))
        and (model is None or row.get("model") == model)
    ]
    expected_models = {model} if model is not None else {"zipformer", "vpcd"}
    expected_count = 2 if surface == "benchmark" and model is not None else len(expected_models)
    if len(selected) != expected_count or {row["model"] for row in selected} != expected_models:
        raise ValueError(
            f"Surface {surface!r} must resolve the canonical artifacts for {sorted(expected_models)}"
        )
    destination_root = Path(destination).resolve()
    staging = destination_root.with_name(destination_root.name + ".staging")
    backup = destination_root.with_name(destination_root.name + ".backup")
    shutil.rmtree(staging, ignore_errors=True)
    shutil.rmtree(backup, ignore_errors=True)
    staging.mkdir(parents=True)
    for descriptor in selected:
        manifest_relative = _safe_relative(descriptor["manifest"])
        manifest_source = source_root / manifest_relative
        _copy(source=manifest_source, destination=staging / manifest_relative)
        manifest = json.loads(manifest_source.read_text(encoding="utf-8"))
        for component in manifest["components"]:
            component_relative = _safe_relative(component["file"])
            _copy(
                source=source_root / component_relative,
                destination=staging / component_relative,
            )
        for fixture_path in dict(manifest.get("fixtures", {})).values():
            fixture_relative = _safe_relative(fixture_path)
            _copy(
                source=source_root / fixture_relative,
                destination=staging / fixture_relative,
            )
    (staging / "model-index.json").write_text(
        json.dumps(
            {"schema_version": 1, "artifacts": selected},
            indent=2,
            sort_keys=True,
        )
        + "\n",
        encoding="utf-8",
    )
    validate_repository(staging, enforce_canonical_contract=False)
    if destination_root.exists():
        destination_root.replace(backup)
    try:
        staging.replace(destination_root)
    except Exception:
        if backup.exists() and not destination_root.exists():
            backup.replace(destination_root)
        raise
    shutil.rmtree(backup, ignore_errors=True)
    return destination_root


def _copy(*, source: Path, destination: Path) -> None:
    """Copy one repository file while preserving its relative structure.

    Args:
        source: Existing source file.
        destination: Generated destination file.

    Returns:
        None.
    """
    if not source.is_file():
        raise FileNotFoundError(source)
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, destination)


def _resolve_relative(root: Path, value: str) -> Path:
    """Resolve and require one safe repository-relative file.

    Args:
        root: Repository root.
        value: POSIX relative file path.

    Returns:
        Existing resolved file.
    """
    path = root / _safe_relative(value)
    if not path.is_file():
        raise FileNotFoundError(path)
    return path


def _safe_relative(value: str) -> Path:
    """Validate a portable path without traversal or machine-specific roots.

    Args:
        value: Candidate relative path.

    Returns:
        Validated relative path.
    """
    normalized = str(value)
    path = Path(normalized)
    if (
        not normalized
        or path.is_absolute()
        or "\\" in normalized
        or ":" in normalized
        or ".." in path.parts
    ):
        raise ValueError(f"Unsafe repository path: {value!r}")
    return path


def _sha256(path: Path) -> str:
    """Calculate lowercase SHA-256 for one repository file.

    Args:
        path: Existing file.

    Returns:
        Lowercase SHA-256.
    """
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> int:
    """Run the repository validator or surface filter command.

    Args:
        None.

    Returns:
        Process exit code.
    """
    parser = argparse.ArgumentParser()
    subcommands = parser.add_subparsers(dest="command", required=True)
    verify = subcommands.add_parser("verify")
    verify.add_argument("--repository", type=Path, required=True)
    filter_command = subcommands.add_parser("filter")
    filter_command.add_argument("--repository", type=Path, required=True)
    filter_command.add_argument("--destination", type=Path, required=True)
    filter_command.add_argument("--surface", required=True)
    filter_command.add_argument("--model", choices=("zipformer", "vpcd"))
    arguments = parser.parse_args()
    if arguments.command == "verify":
        validate_repository(arguments.repository)
    else:
        filter_repository(
            repository=arguments.repository,
            destination=arguments.destination,
            surface=arguments.surface,
            model=arguments.model,
        )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
