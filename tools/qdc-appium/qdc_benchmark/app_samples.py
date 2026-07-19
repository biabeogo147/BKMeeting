"""Parse and compare main-application sample evidence from Android logcat."""

from __future__ import annotations

import json
from collections.abc import Iterable, Mapping
from typing import Any

_RESULT_MARKER = "APP_SAMPLE_RESULT "
_EXPECTED_SAMPLE_IDS = tuple(f"sample-{index}" for index in range(1, 11))
_EXPECTED_ARTIFACTS = {
    "cpu": {
        "zipformer_artifact_id": (
            "zipformer__q-none-fp32-fp32-none__s-enc1x2009x80-dec1x2-"
            "join1x512__c-none-cpu-none"
        ),
        "zipformer_primary_checksum": (
            "8a843d422adb4e5d44e2c897f173277c28da36e897e0e77f021d8b084ebd9d42"
        ),
        "vpcd_artifact_id": (
            "vpcd__q-none-fp32-fp32-none__s-src1x384-dec1x64__c-none-cpu-none"
        ),
        "vpcd_primary_checksum": (
            "edc771657c346a02573d0be351dfa6bbff0b48d42820be4cbe13e338574e7e5d"
        ),
    },
    "npu": {
        "zipformer_artifact_id": (
            "zipformer__q-aimet-int8-int16-encoder-matmul__s-"
            "enc1x2009x80-dec1x2-join1x512__c-aihub-qnn-htp-encoder"
        ),
        "zipformer_primary_checksum": (
            "8568fdc6902679c5eda866c7ea5ce82a203a2d79a628c8d89d838e353539415d"
        ),
        "vpcd_artifact_id": (
            "vpcd__q-aimet-int8-int16-encoder-matmul__s-src1x384-dec1x64__"
            "c-aihub-qnn-htp-model"
        ),
        "vpcd_primary_checksum": (
            "c2886b67e06461ddb9d8ee311afa7ef7bf4c48dc17fc9b27b5f26102a2384cb4"
        ),
    },
}


def parse_application_sample_log(lines: Iterable[str]) -> dict[str, dict[str, Any]]:
    """Parse canonical application sample records from logcat lines.

    Args:
        lines: Text lines captured from the CPU or NPU application run.

    Returns:
        Records keyed by stable sample identity.

    Raises:
        ValueError: If a record is malformed, duplicated, or incomplete.
    """
    records: dict[str, dict[str, Any]] = {}
    for line in lines:
        marker_index = line.find(_RESULT_MARKER)
        if marker_index < 0:
            continue
        payload = json.loads(line[marker_index + len(_RESULT_MARKER) :].strip())
        sample_id = payload.get("sample_id")
        if sample_id not in _EXPECTED_SAMPLE_IDS:
            raise ValueError(f"Unexpected application sample identity: {sample_id!r}")
        if sample_id in records:
            raise ValueError(f"Duplicate application sample result: {sample_id}")
        for field in (
            "raw_text",
            "final_text",
            "zipformer_artifact_id",
            "zipformer_primary_checksum",
            "vpcd_artifact_id",
            "vpcd_primary_checksum",
        ):
            if not isinstance(payload.get(field), str) or not payload[field]:
                raise ValueError(f"Application sample {sample_id} is missing {field}")
        records[sample_id] = payload
    missing = [sample_id for sample_id in _EXPECTED_SAMPLE_IDS if sample_id not in records]
    if missing:
        raise ValueError(f"Application sample evidence is incomplete: {missing}")
    return records


def compare_application_samples(
    cpu_records: Mapping[str, Mapping[str, Any]],
    npu_records: Mapping[str, Mapping[str, Any]],
) -> dict[str, Any]:
    """Compare exact CPU and NPU outputs for all ten bundled audio samples.

    Args:
        cpu_records: Canonical FP32 CPU records keyed by sample identity.
        npu_records: Canonical QNN HTP records keyed by sample identity.

    Returns:
        Machine-readable exact-parity summary without text normalization.

    Raises:
        ValueError: If either record set is incomplete or violates artifact identity.
    """
    expected = set(_EXPECTED_SAMPLE_IDS)
    if set(cpu_records) != expected or set(npu_records) != expected:
        raise ValueError("CPU and NPU evidence must each contain exactly ten samples")
    _validate_artifact_contract(cpu_records, "cpu")
    _validate_artifact_contract(npu_records, "npu")

    mismatches: list[dict[str, Any]] = []
    raw_exact = 0
    final_exact = 0
    for sample_id in _EXPECTED_SAMPLE_IDS:
        raw_equal = cpu_records[sample_id]["raw_text"] == npu_records[sample_id]["raw_text"]
        final_equal = (
            cpu_records[sample_id]["final_text"]
            == npu_records[sample_id]["final_text"]
        )
        raw_exact += int(raw_equal)
        final_exact += int(final_equal)
        if not raw_equal or not final_equal:
            mismatches.append(
                {
                    "sample_id": sample_id,
                    "raw_equal": raw_equal,
                    "final_equal": final_equal,
                }
            )
    return {
        "valid": raw_exact == 10 and final_exact == 10,
        "sample_count": 10,
        "raw_exact": raw_exact,
        "final_exact": final_exact,
        "cpu_artifacts": _EXPECTED_ARTIFACTS["cpu"],
        "npu_artifacts": _EXPECTED_ARTIFACTS["npu"],
        "mismatches": mismatches,
    }


def _validate_artifact_contract(
    records: Mapping[str, Mapping[str, Any]],
    runtime: str,
) -> None:
    """Require every sample record to identify the exact canonical artifacts.

    Args:
        records: Records from one runtime surface.
        runtime: Expected runtime surface contract.

    Returns:
        None.

    Raises:
        ValueError: If a record references unexpected artifact bytes.
    """
    expected = _EXPECTED_ARTIFACTS[runtime]
    for sample_id, record in records.items():
        for field, expected_value in expected.items():
            if record.get(field) != expected_value:
                raise ValueError(
                    f"Application sample {sample_id} has unexpected {runtime} {field}"
                )
