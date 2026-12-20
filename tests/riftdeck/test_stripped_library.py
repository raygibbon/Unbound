#!/usr/bin/env python3
"""Verify stripped-library staging avoids needless replacements."""

from pathlib import Path
import subprocess
import tempfile


helper = Path(__file__).resolve().parents[2] / "tools/riftdeck/stage-stripped-library.py"
with tempfile.TemporaryDirectory() as directory:
    root = Path(directory)
    source = root / "libmain-unstripped.so"
    destination = root / "jni/libmain.so"
    stamp = root / "jni/.libmain.json"
    strip_tool = root / "strip"
    source.write_bytes(b"engine binary")
    strip_tool.write_text("#!/bin/sh\nexit 0\n")
    strip_tool.chmod(0o755)

    def stage():
        subprocess.run(
            ["python3", str(helper), str(source), str(destination), str(stamp), str(strip_tool)],
            check=True,
        )

    stage()
    initial_mtime = destination.stat().st_mtime_ns
    stage()
    assert destination.stat().st_mtime_ns == initial_mtime
    stamp.write_text("[]")
    stage()
    assert destination.read_bytes() == source.read_bytes()
    destination.write_bytes(b"corrupted")
    stage()
    assert destination.read_bytes() == source.read_bytes()
    source.write_bytes(b"new engine binary")
    stage()
    assert destination.read_bytes() == source.read_bytes()

print("PASS: native library staging, unchanged inputs, and tamper repair")
