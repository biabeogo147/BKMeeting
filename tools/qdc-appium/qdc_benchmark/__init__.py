"""Qualcomm Device Cloud Appium benchmark contracts."""

from __future__ import annotations

from dataclasses import dataclass


FP32_CPU_CONFIGURATION = "fp32-fixed-shape-onnxruntime-cpu"
QDQ_CPU_CONFIGURATION = "aimet-int8-int16-encoder-matmul-onnxruntime-cpu"
NPU_CONFIGURATION = "aimet-int8-int16-encoder-matmul-aihub-qnn-htp"
CONFIGURATIONS = (FP32_CPU_CONFIGURATION, QDQ_CPU_CONFIGURATION, NPU_CONFIGURATION)


@dataclass(frozen=True)
class ScheduledRun:
    """Describe one configuration execution in a balanced round."""

    round_index: int
    ordinal: int
    configuration: str
    provider: str
    representation: str


def balanced_runs() -> tuple[ScheduledRun, ...]:
    """Return nine runs where each configuration occupies every position.

    Returns:
        Three balanced rounds of FP32 CPU, QDQ CPU, and QNN HTP NPU.
    """
    providers = {
        CONFIGURATIONS[0]: ("onnxruntime-cpu", "fp32-onnx"),
        CONFIGURATIONS[1]: ("onnxruntime-cpu", "aimet-qdq-onnx"),
        CONFIGURATIONS[2]: ("qnn-htp", "epcontext"),
    }
    output = []
    for round_offset in range(3):
        ordered = CONFIGURATIONS[round_offset:] + CONFIGURATIONS[:round_offset]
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
    "QDQ_CPU_CONFIGURATION",
    "ScheduledRun",
    "balanced_runs",
]
