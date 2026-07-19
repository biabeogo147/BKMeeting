"""Mechanical validation for raw Android benchmark result sets."""

from __future__ import annotations

import math
from collections import Counter
from typing import Mapping, Sequence

from qdc_benchmark import CONFIGURATIONS, NPU_CONFIGURATION


def validate_result_set(model: str, rows: Sequence[Mapping[str, object]]) -> None:
    """Require a complete same-device, same-repository six-run result set.

    Args:
        model: Canonical model family expected in every result.
        rows: Parsed Android result mappings from one Automated Job.

    Returns:
        None.

    Raises:
        ValueError: If completeness, timing, placement, or provenance is invalid.
    """
    normalized = [dict(row) for row in rows]
    counts = Counter(str(row.get("configuration")) for row in normalized)
    if len(normalized) != 6 or any(counts[name] != 3 for name in CONFIGURATIONS):
        raise ValueError("Result set must contain three runs for every configuration")
    if any(row.get("schema_version") != 2 or row.get("model") != model for row in normalized):
        raise ValueError("Result schema or model does not match the Appium package")
    if any(
        len(row.get("latency_ms", ())) != 100
        or not all(math.isfinite(float(value)) for value in row.get("latency_ms", ()))
        for row in normalized
    ):
        raise ValueError("Every result must contain 100 finite latency observations")
    devices = {str(row.get("device_fingerprint", "")).strip() for row in normalized}
    if len(devices) != 1 or "" in devices:
        raise ValueError("All results must come from one physical device")
    payloads = {str(row.get("payload_manifest_checksum", "")).strip() for row in normalized}
    artifacts_by_configuration = {
        configuration: {
            str(row.get("artifact_id", "")).strip()
            for row in normalized
            if row.get("configuration") == configuration
        }
        for configuration in CONFIGURATIONS
    }
    if (
        any(len(values) != 1 or "" in values for values in artifacts_by_configuration.values())
        or len(payloads) != 1
        or "" in payloads
    ):
        raise ValueError("Each configuration must use one artifact from one model repository")
    expected_quality_contract = {
        "zipformer": "zipformer-transcript-parity-5-of-5",
        "vpcd": "vpcd-teacher-forced-top1-25-of-25",
    }.get(model)
    if expected_quality_contract is None or not all(
        row.get("quality_passed") is True
        and row.get("quality_contract") == expected_quality_contract
        for row in normalized
    ):
        raise ValueError("Every result must pass the model-specific quality contract")
    npu_rows = [row for row in normalized if row.get("configuration") == NPU_CONFIGURATION]
    if not all(
        row.get("execution_provider") == "qnn-htp"
        and row.get("requested_provider") == "qnn-htp"
        and row.get("qnn_backend") == "libQnnHtp.so"
        and row.get("cpu_fallback_disabled") is True
        and row.get("htp_execution_observed") is True
        and row.get("strict_npu") is True
        and bool(str(row.get("profiling_artifact", "")).strip())
        and len(str(row.get("profiling_artifact_checksum", ""))) == 64
        for row in npu_rows
    ):
        raise ValueError("NPU results must prove strict QNN HTP execution without fallback")
