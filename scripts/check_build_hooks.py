#!/usr/bin/env python3
"""Compatibility entry point for the canonical source-only release safety gate."""
from pathlib import Path
import runpy

if __name__ == "__main__":
    runpy.run_path(str(Path(__file__).resolve().parents[1] / "tools/check_release_safety.py"), run_name="__main__")
