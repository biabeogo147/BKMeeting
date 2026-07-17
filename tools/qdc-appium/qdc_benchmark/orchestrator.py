"""Fresh-process Appium orchestration for one model comparison."""

from __future__ import annotations

import json
import tempfile
from pathlib import Path
from typing import Protocol

from qdc_benchmark import balanced_runs
from qdc_benchmark.results import validate_result_set


class AdbClient(Protocol):
    """Define shell and pull operations needed by the QDC workflow."""

    def run(self, *arguments: str) -> None:
        """Run one adb command and require success."""
        ...

    def pull(self, remote: str, local: Path) -> None:
        """Pull one device result file to the QDC logs directory."""
        ...


class AppiumDriver(Protocol):
    """Define the two minimal UI actions used by the benchmark activity."""

    def click_run(self) -> None:
        """Click the benchmark activity run button."""
        ...

    def wait_for_completion(self) -> str:
        """Wait for and return `COMPLETED` or `FAILED`."""
        ...


def run_model_benchmark(
    *,
    model: str,
    payload_root: Path,
    results_root: Path,
    adb: AdbClient,
    driver: AppiumDriver,
    app_package: str,
) -> tuple[Path, ...]:
    """Execute nine fresh app processes and collect their JSON results.

    Args:
        model: Canonical model family contained in the package.
        payload_root: Extracted model payload directory.
        results_root: Host/QDC directory receiving raw result files.
        adb: Device command adapter.
        driver: Minimal Appium UI adapter.
        app_package: Installed benchmark application ID.

    Returns:
        Nine local raw result paths in execution order.

    Raises:
        RuntimeError: If the activity reports failure or a result is not pulled.
    """
    device_root = f"/sdcard/Android/data/{app_package}/files/benchmark"
    adb.run("shell", "rm", "-rf", device_root)
    adb.run("shell", "mkdir", "-p", device_root)
    adb.run("push", str(Path(payload_root).resolve()) + "/.", device_root + "/")
    collected = []
    activity = f"{app_package}/com.navis.bkacs.benchmark.BenchmarkActivity"
    with tempfile.TemporaryDirectory() as temporary:
        temporary_root = Path(temporary)
        for scheduled in balanced_runs():
            artifact_directory = {
                "fp32-onnx": "components/fp32",
                "aimet-qdq-onnx": "components/qdq",
                "epcontext": "components/compiled",
            }[scheduled.representation]
            request = {
                "schema_version": 1,
                "model": model,
                "configuration": scheduled.configuration,
                "representation": scheduled.representation,
                "provider": scheduled.provider,
                "artifact_directory": artifact_directory,
                "fixture_manifest": "benchmark-manifest.json",
                "run_index": scheduled.round_index,
                "warmup_iterations": 10,
                "measurement_iterations": 100,
            }
            request_path = temporary_root / "request.json"
            request_path.write_text(json.dumps(request, sort_keys=True) + "\n", encoding="utf-8")
            adb.run("push", request_path.as_posix(), device_root + "/request.json")
            adb.run("shell", "am", "force-stop", app_package)
            adb.run(
                "shell",
                "am",
                "start",
                "-n",
                activity,
                "--es",
                "benchmark_request_path",
                "request.json",
            )
            driver.click_run()
            status = driver.wait_for_completion()
            if status != "COMPLETED":
                raise RuntimeError(
                    f"Benchmark activity failed for {scheduled.configuration} round {scheduled.round_index}"
                )
            file_name = f"result-{scheduled.configuration}-{scheduled.round_index}.json"
            local = Path(results_root).resolve() / model / "raw" / file_name
            adb.pull(device_root + "/results/" + file_name, local)
            if not local.is_file():
                raise RuntimeError(f"Benchmark result was not pulled: {local}")
            collected.append(local)
    parsed = [json.loads(path.read_text(encoding="utf-8")) for path in collected]
    validate_result_set(model, parsed)
    return tuple(collected)
