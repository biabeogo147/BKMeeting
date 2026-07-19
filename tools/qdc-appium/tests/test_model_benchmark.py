"""Qualcomm Device Cloud entrypoint for model-level Appium benchmarks."""

from __future__ import annotations

import os
import subprocess
import sys
from pathlib import Path

import pytest

_PACKAGE_ROOT = Path(__file__).resolve().parents[1]
if str(_PACKAGE_ROOT) not in sys.path:
    sys.path.insert(0, str(_PACKAGE_ROOT))

from appium import webdriver
from appium.options.android import UiAutomator2Options
from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import WebDriverWait

from qdc_benchmark.orchestrator import run_model_benchmark


class SubprocessAdb:
    """Execute adb commands available inside the QDC test worker."""

    def run(self, *arguments: str) -> None:
        """Run adb and raise when it fails.

        Args:
            arguments: Arguments following the adb executable.

        Returns:
            None.
        """
        subprocess.run(["adb", *arguments], check=True)

    def pull(self, remote: str, local: Path) -> None:
        """Pull a device result into the QDC log mount.

        Args:
            remote: Device file path.
            local: Host/QDC result path.

        Returns:
            None.
        """
        local.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(["adb", "pull", remote, local.as_posix()], check=True)


class MinimalDriver:
    """Adapt Appium WebDriver to the benchmark activity contract."""

    def __init__(self, driver) -> None:
        """Store the connected Appium driver.

        Args:
            driver: Connected UiAutomator2 WebDriver.

        Returns:
            None.
        """
        self.driver = driver

    def click_run(self) -> None:
        """Wait for and click the single benchmark action.

        Returns:
            None.
        """
        WebDriverWait(self.driver, 60).until(
            lambda active: active.find_element(
                By.ID,
                "com.navis.bkacs.benchmark:id/benchmark_run",
            ).is_enabled()
        )
        self.driver.find_element(
            By.ID,
            "com.navis.bkacs.benchmark:id/benchmark_run",
        ).click()

    def wait_for_completion(self) -> str:
        """Wait for terminal activity status.

        Returns:
            `COMPLETED` or `FAILED` from the activity content description.
        """
        element = WebDriverWait(self.driver, 7200).until(
            lambda active: _terminal_status(active)
        )
        return str(element.get_attribute("contentDescription"))


def _terminal_status(driver):
    """Return the terminal status element when the activity has finished.

    Args:
        driver: Connected Appium driver.

    Returns:
        Status element when completed or failed, otherwise `False`.
    """
    element = driver.find_element(
        By.ID,
        "com.navis.bkacs.benchmark:id/benchmark_status",
    )
    value = element.get_attribute("contentDescription")
    return element if value in {"COMPLETED", "FAILED"} else False


@pytest.mark.skipif(
    not (_PACKAGE_ROOT / "package-manifest.json").is_file(),
    reason="QDC package manifest is created only in the uploaded Appium ZIP",
)
def test_model_benchmark() -> None:
    """Run all CPU/NPU configurations for the package model.

    Returns:
        None.
    """
    package_manifest = __import__("json").loads(
        (_PACKAGE_ROOT / "package-manifest.json").read_text(encoding="utf-8")
    )
    model = os.environ.get("BENCHMARK_MODEL") or package_manifest["model"]
    app_package = "com.navis.bkacs.benchmark"
    options = UiAutomator2Options()
    options.platform_name = "Android"
    options.app_package = app_package
    options.app_activity = "com.navis.bkacs.benchmark.BenchmarkActivity"
    options.no_reset = True
    driver = webdriver.Remote(
        os.environ.get("APPIUM_SERVER_URL", "http://127.0.0.1:4723/wd/hub"),
        options=options,
    )
    try:
        paths = run_model_benchmark(
            model=model,
            model_repository_root=_PACKAGE_ROOT / "model-repository",
            results_root=Path("/qdc/logs"),
            adb=SubprocessAdb(),
            driver=MinimalDriver(driver),
            app_package=app_package,
        )
        assert len(paths) == 6
    finally:
        driver.quit()
