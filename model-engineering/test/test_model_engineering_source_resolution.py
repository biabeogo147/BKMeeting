from __future__ import annotations

from pathlib import Path

import pytest

from model_engineering.integrations.aihub import EvidenceStore
from model_engineering.pipeline import ModelPipeline
from model_engineering.models import get_recipe
from model_engineering.models.vpcd.adapter import VpcdAdapter
from model_engineering.models.zipformer.adapter import ZipformerAdapter


def test_adapters_resolve_sources_from_shared_canonical_model_repository(tmp_path: Path) -> None:
    """Verify the module resolves the shared FP32 set without mixing partial local files.

    Args:
        tmp_path: Isolated workspace used to simulate an arbitrary checkout name.

    Returns:
        None.
    """
    root = tmp_path / "custom-checkout"
    model_repo = root / "model-engineering"
    model_repo.mkdir(parents=True)
    partial = model_repo / "assets/vietnamese-punc-cap-denorm-v1/onnx/model.fp32.onnx"
    partial.parent.mkdir(parents=True)
    partial.write_bytes(b"partial")
    bk_repository = (
        root
        / "modelassets"
        / "src"
        / "main"
        / "assets"
        / "model-repository"
        / "artifacts"
    )
    zip_primary = bk_repository / "zipformer" / "fp32-fixed-shape" / "cpu"
    zip_support = bk_repository / "zipformer" / "shared-fp32-cpu"
    vpcd_primary = bk_repository / "vpcd" / "fp32-fixed-shape" / "cpu"
    vpcd_support = bk_repository / "vpcd" / "shared-fp32-cpu"
    for directory in (zip_primary, zip_support, vpcd_primary, vpcd_support):
        directory.mkdir(parents=True)
    for name in ("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt"):
        destination = zip_primary if name == "encoder.onnx" else zip_support
        (destination / name).write_bytes(name.encode())
    (vpcd_primary / "model.onnx").write_bytes(b"model")
    for name in (
        "tokenizer.encode.onnx",
        "tokenizer.decode.onnx",
        "tokenizer.to_model_id_map.json",
        "tokenizer.from_model_id_map.json",
    ):
        (vpcd_support / name).write_bytes(name.encode())
    calibration = model_repo / "assets" / "punctuation" / "default_golden_samples.jsonl"
    calibration.parent.mkdir(parents=True)
    calibration.write_text('{"raw_text":"xin chào"}\n', encoding="utf-8")

    zip_sources = ZipformerAdapter(model_repo).source_files(
        get_recipe("zipformer", "fp32-fixed-shape")
    )
    vpcd_sources = VpcdAdapter(model_repo).source_files(
        get_recipe("vpcd", "aimet-int8-int16-encoder-matmul")
    )

    assert zip_sources["encoder"] == zip_primary / "encoder.onnx"
    assert vpcd_sources["model"] == vpcd_primary / "model.onnx"
    assert vpcd_sources["tokenizer_encode"] == vpcd_support / "tokenizer.encode.onnx"
    assert vpcd_sources["calibration_text"] == calibration

    external = tmp_path / "model.bin"
    external.write_bytes(b"external")
    validated_components = {
        "encoder": zip_primary / "encoder.onnx",
        "decoder": zip_support / "decoder.onnx",
        "joiner": zip_support / "joiner.onnx",
        "tokens": zip_support / "tokens.txt",
    }
    bundle = ZipformerAdapter(model_repo).bundle_components(
        get_recipe("zipformer", "fp32-fixed-shape-aihub-encoder"),
        validated_components,
        {
            "encoder": zip_primary / "encoder.onnx",
            "encoder_external_data": external,
        },
    )
    assert bundle["encoder_external_data"] == (external, "qnn-htp", "onnx-external-data")


@pytest.mark.parametrize(("family", "adapter"), [("zipformer", ZipformerAdapter), ("vpcd", VpcdAdapter)])
def test_missing_bundle_fails_before_preparation(tmp_path: Path, family, adapter) -> None:
    """Check an empty module reports missing files without running a model.

    Args:
        tmp_path: Temporary directory for an isolated checkout.
        family: Model family whose FP32 sources are missing.
        adapter: Adapter class for the selected family.

    Returns:
        None.
    """
    module = tmp_path / "checkout" / "model-engineering"
    module.mkdir(parents=True)
    pipeline = ModelPipeline(
        build_root=module / "build",
        evidence_store=EvidenceStore(tmp_path / "evidence"),
        aihub_client=None,
    )
    with pytest.raises(FileNotFoundError, match="Missing model source files"):
        pipeline.run(
            recipe=get_recipe(family, "fp32-fixed-shape"),
            adapter=adapter(module),
            through="prepare",
        )
