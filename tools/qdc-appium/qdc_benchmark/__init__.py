"""Qualcomm Device Cloud Appium benchmark contracts."""

from __future__ import annotations

from dataclasses import dataclass


FP32_CPU_CONFIGURATION = "fp32-fixed-shape-onnxruntime-cpu"
NPU_CONFIGURATION = "aimet-int8-int16-encoder-matmul-aihub-qnn-htp"
CONFIGURATIONS = (FP32_CPU_CONFIGURATION, NPU_CONFIGURATION)


@dataclass(frozen=True)
class ScheduledRun:
    """Describe one configuration execution in a balanced round."""

    round_index: int
    ordinal: int
    configuration: str
    provider: str
    representation: str


def balanced_runs() -> tuple[ScheduledRun, ...]:
    """Return six runs with alternating CPU-first and NPU-first ordering.

    Returns:
        Three rounds of FP32 CPU and QNN HTP NPU measurements.
    """
    providers = {
        FP32_CPU_CONFIGURATION: ("onnxruntime-cpu", "onnx-fp32-fixed-shape"),
        NPU_CONFIGURATION: ("qnn-htp", "onnx-epcontext-external-binary"),
    }
    output = []
    for round_offset in range(3):
        ordered = CONFIGURATIONS if round_offset % 2 == 0 else tuple(reversed(CONFIGURATIONS))
        for ordinal, configuration in enumerate(ordered, start=1):
            provider, representation = providers[configuration]
            output.append(
                ScheduledRun(
                    round_index=round_offset + 1,
                    ordinal=ordinal,
                    configuration=configuration,
                    provider=provider,
                    representation=representation,
                )
            )
    return tuple(output)


__all__ = [
    "CONFIGURATIONS",
    "FP32_CPU_CONFIGURATION",
    "NPU_CONFIGURATION",
    "ScheduledRun",
    "balanced_runs",
]
