"""Command-line builder for model-specific QDC Appium packages."""

from __future__ import annotations

import argparse
from pathlib import Path
from typing import Sequence

from qdc_benchmark.package import build_test_package


def main(argv: Sequence[str] | None = None) -> int:
    """Parse package inputs and create one ZIP64 test package.

    Args:
        argv: Optional explicit command-line arguments.

    Returns:
        Zero after the package is created.
    """
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", choices=("zipformer", "vpcd"), required=True)
    parser.add_argument("--model-repository", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args(argv)
    path = build_test_package(
        model=args.model,
        model_repository_root=Path(args.model_repository),
        source_root=Path(__file__).resolve().parent,
        output_path=Path(args.output),
    )
    print(path)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
