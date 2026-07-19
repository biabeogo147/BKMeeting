from __future__ import annotations

import hashlib
import json
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

from qdc_benchmark import CONFIGURATIONS, balanced_runs
from qdc_benchmark.orchestrator import run_model_benchmark
from qdc_benchmark.package import build_test_package
from qdc_benchmark.results import validate_result_set


class ScheduleTest(unittest.TestCase):
    """Validate deterministic cross-runtime execution ordering."""

    def test_every_configuration_runs_three_times_with_alternating_order(self) -> None:
        """Require three rounds with alternating CPU-first and NPU-first order."""
        runs = balanced_runs()

        self.assertEqual(6, len(runs))
        self.assertEqual(
            {configuration: 3 for configuration in CONFIGURATIONS},
            {
                configuration: sum(run.configuration == configuration for run in runs)
                for configuration in CONFIGURATIONS
            },
        )
        self.assertEqual(CONFIGURATIONS[0], runs[0].configuration)
        self.assertEqual(CONFIGURATIONS[1], runs[2].configuration)


class PackageTest(unittest.TestCase):
    """Validate QDC ZIP structure and payload provenance."""

    def test_builder_keeps_payload_relative_and_model_specific(self) -> None:
        """Build a model-specific ZIP without machine-local paths."""
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            repository = _fake_repository(root, model="zipformer")
            output = root / "zipformer.zip"

            build_test_package(
                model="zipformer",
                model_repository_root=repository,
                source_root=Path(__file__).resolve().parents[1],
                output_path=output,
                enforce_canonical_contract=False,
            )

            with zipfile.ZipFile(output) as archive:
                names = set(archive.namelist())
                self.assertIn("requirements.txt", names)
                self.assertIn("tests/test_model_benchmark.py", names)
                self.assertIn("model-repository/model-index.json", names)
                self.assertIn("model-repository/fixtures/zipformer/fixture-manifest.json", names)
                self.assertTrue(all(not name.startswith("/") for name in names))
                package_manifest = json.loads(archive.read("package-manifest.json"))
                self.assertEqual(
                    64,
                    len(package_manifest["model_repository_index_checksum"]),
                )
                self.assertEqual(2, len(package_manifest["artifact_ids"]))

    def test_extracted_entrypoint_collects_when_only_tests_directory_is_on_sys_path(self) -> None:
        """Collect the packaged test without relying on the repository import path."""
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            repository = _fake_repository(root, model="zipformer")
            package = root / "zipformer.zip"
            build_test_package(
                model="zipformer",
                model_repository_root=repository,
                source_root=Path(__file__).resolve().parents[1],
                output_path=package,
                enforce_canonical_contract=False,
            )
            extracted = root / "extracted"
            with zipfile.ZipFile(package) as archive:
                archive.extractall(extracted)

            completed = subprocess.run(
                [
                    sys.executable,
                    "-I",
                    "-m",
                    "pytest",
                    "--collect-only",
                    "-q",
                    "test_model_benchmark.py",
                ],
                cwd=extracted / "tests",
                check=False,
                capture_output=True,
                text=True,
            )

            self.assertEqual(0, completed.returncode, completed.stdout + completed.stderr)

    def test_entrypoint_uses_the_qdc_appium_base_path_by_default(self) -> None:
        """Require the WebDriver endpoint documented by Qualcomm Device Cloud."""
        entrypoint = (
            Path(__file__).resolve().parents[1] / "tests" / "test_model_benchmark.py"
        ).read_text(encoding="utf-8")

        self.assertIn("http://127.0.0.1:4723/wd/hub", entrypoint)


class ResultValidationTest(unittest.TestCase):
    """Validate raw QDC result completeness and provenance."""

    def test_rejects_results_from_multiple_physical_devices(self) -> None:
        """Reject a result set whose device fingerprint changes mid-job."""
        rows = [_fake_result(run.configuration, run.round_index) for run in balanced_runs()]
        rows[-1]["device_fingerprint"] = "different-device"

        with self.assertRaisesRegex(ValueError, "physical device"):
            validate_result_set("zipformer", rows)


class FakeAdb:
    """Record device commands while materializing pulled result files."""

    def __init__(self) -> None:
        """Initialize deterministic profile content and evidence fields."""
        self.commands: list[tuple[str, ...]] = []
        self.profile_bytes = b'{"cat":"Node","args":{"provider":"QNNExecutionProvider"}}\n'
        self.profile_checksum = hashlib.sha256(self.profile_bytes).hexdigest()
        self.profile_artifact = "results/profiles/profile-{run_index}.json"

    def run(self, *arguments: str) -> None:
        """Record one fake adb invocation."""
        self.commands.append(tuple(arguments))

    def pull(self, remote: str, local: Path) -> None:
        """Materialize one deterministic fake device result."""
        self.commands.append(("pull", remote, local.as_posix()))
        local.parent.mkdir(parents=True, exist_ok=True)
        if local.parent.name == "profiles":
            local.write_bytes(self.profile_bytes)
            return
        stem = local.stem.removeprefix("result-")
        configuration, run_index = stem.rsplit("-", 1)
        result = _fake_result(configuration, int(run_index))
        if configuration.endswith("aihub-qnn-htp"):
            result["profiling_artifact"] = self.profile_artifact.format(run_index=run_index)
            result["profiling_artifact_checksum"] = self.profile_checksum
        local.write_text(
            json.dumps(result),
            encoding="utf-8",
        )


class FakeDriver:
    """Record Appium UI actions for one benchmark process."""

    def __init__(self) -> None:
        self.clicks = 0
        self.waits = 0

    def click_run(self) -> None:
        """Record clicking the minimal benchmark button."""
        self.clicks += 1

    def wait_for_completion(self) -> str:
        """Return deterministic successful activity status."""
        self.waits += 1
        return "COMPLETED"


class OrchestratorTest(unittest.TestCase):
    """Validate fresh-process execution and evidence collection."""

    def test_runs_six_fresh_processes_and_pulls_npu_profiles(self) -> None:
        """Collect six result JSON files and three raw NPU profiler artifacts."""
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            repository = root / "model-repository"
            repository.mkdir()
            results = root / "results"
            adb = FakeAdb()
            driver = FakeDriver()

            paths = run_model_benchmark(
                model="zipformer",
                model_repository_root=repository,
                results_root=results,
                adb=adb,
                driver=driver,
                app_package="com.navis.bkacs.benchmark",
            )

            self.assertEqual(6, len(paths))
            self.assertEqual(6, driver.clicks)
            self.assertEqual(6, driver.waits)
            self.assertEqual(
                6,
                sum(command[:3] == ("shell", "am", "force-stop") for command in adb.commands),
            )
            self.assertEqual(
                6,
                sum(command[:3] == ("shell", "am", "start") for command in adb.commands),
            )
            pulls = [command for command in adb.commands if command[0] == "pull"]
            self.assertEqual(9, len(pulls))
            profiles = sorted((results / "zipformer" / "raw" / "profiles").glob("*.json"))
            self.assertEqual(3, len(profiles))
            self.assertTrue(all(path.read_bytes() == adb.profile_bytes for path in profiles))
            self.assertEqual(
                ("shell", "rm", "-rf", "/sdcard/Android/data/com.navis.bkacs.benchmark/files/benchmark"),
                adb.commands[0],
            )

    def test_rejects_npu_profile_outside_device_profile_directory(self) -> None:
        """Reject a result that points outside the device profile directory."""
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            repository = root / "model-repository"
            repository.mkdir()
            adb = FakeAdb()
            adb.profile_artifact = "results/profiles/..\\request.json"

            with self.assertRaisesRegex(RuntimeError, "profile path"):
                run_model_benchmark(
                    model="zipformer",
                    model_repository_root=repository,
                    results_root=root / "results",
                    adb=adb,
                    driver=FakeDriver(),
                    app_package="com.navis.bkacs.benchmark",
                )

    def test_rejects_npu_profile_with_wrong_checksum(self) -> None:
        """Reject a pulled profile whose bytes do not match result provenance."""
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            repository = root / "model-repository"
            repository.mkdir()
            adb = FakeAdb()
            adb.profile_checksum = "0" * 64

            with self.assertRaisesRegex(RuntimeError, "profile checksum"):
                run_model_benchmark(
                    model="zipformer",
                    model_repository_root=repository,
                    results_root=root / "results",
                    adb=adb,
                    driver=FakeDriver(),
                    app_package="com.navis.bkacs.benchmark",
                )


def _fake_result(configuration: str, run_index: int) -> dict[str, object]:
    """Build one mechanically valid fake Android result.

    Args:
        configuration: Canonical benchmark configuration.
        run_index: One-based balanced schedule round.

    Returns:
        Deterministic raw result mapping.
    """
    uses_npu = configuration.endswith("aihub-qnn-htp")
    return {
        "schema_version": 2,
        "model": "zipformer",
        "configuration": configuration,
        "run_index": run_index,
        "execution_provider": "qnn-htp" if uses_npu else "onnxruntime-cpu",
        "requested_provider": "qnn-htp" if uses_npu else "onnxruntime-cpu",
        "qnn_backend": "libQnnHtp.so" if uses_npu else "",
        "cpu_fallback_disabled": uses_npu,
        "htp_execution_observed": uses_npu,
        "profiling_artifact": "results/profiles/profile.json" if uses_npu else "",
        "profiling_artifact_checksum": "b" * 64 if uses_npu else "",
        "strict_npu": uses_npu,
        "quality_passed": True,
        "quality_contract": "zipformer-transcript-parity-5-of-5",
        "latency_ms": [1.0] * 100,
        "device_fingerprint": "device",
        "artifact_id": "artifact",
        "payload_manifest_checksum": "a" * 64,
    }


def _fake_repository(root: Path, *, model: str) -> Path:
    """Create a small two-artifact canonical repository for package tests.

    Args:
        root: Temporary test root.
        model: Model family included in both benchmark representations.

    Returns:
        Complete fake repository root.
    """
    repository = root / "repository"
    fixture = repository / "fixtures" / model / "fixture-manifest.json"
    fixture.parent.mkdir(parents=True)
    fixture.write_text(
        json.dumps({"schema_version": 1, "model": model, "fixtures": []}),
        encoding="utf-8",
    )
    descriptors = []
    for configuration, execution_target, representation in (
        ("fp32-fixed-shape", "cpu", "onnx-fp32-fixed-shape"),
        (
            "aimet-int8-int16-encoder-matmul",
            "qnn-htp",
            "onnx-epcontext-external-binary",
        ),
    ):
        component = repository / "artifacts" / model / configuration / "model.onnx"
        component.parent.mkdir(parents=True, exist_ok=True)
        component.write_bytes(configuration.encode("utf-8"))
        manifest_relative = Path("manifests") / model / f"{configuration}.json"
        manifest = repository / manifest_relative
        manifest.parent.mkdir(parents=True, exist_ok=True)
        artifact_id = f"{model}__{configuration}"
        manifest.write_text(
            json.dumps(
                {
                    "schema_version": 2,
                    "artifact_id": artifact_id,
                    "components": [
                        {
                            "role": "model",
                            "file": component.relative_to(repository).as_posix(),
                            "checksum": hashlib.sha256(component.read_bytes()).hexdigest(),
                        }
                    ],
                    "fixtures": {
                        "manifest": fixture.relative_to(repository).as_posix(),
                    },
                }
            ),
            encoding="utf-8",
        )
        descriptors.append(
            {
                "model": model,
                "configuration": configuration,
                "artifact_id": artifact_id,
                "manifest": manifest_relative.as_posix(),
                "representation": representation,
                "execution_target": execution_target,
                "build_surfaces": ["benchmark"],
            }
        )
    repository.mkdir(exist_ok=True)
    (repository / "model-index.json").write_text(
        json.dumps({"schema_version": 1, "artifacts": descriptors}),
        encoding="utf-8",
    )
    return repository


if __name__ == "__main__":
    unittest.main()
