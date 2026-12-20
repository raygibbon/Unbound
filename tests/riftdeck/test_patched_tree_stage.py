#!/usr/bin/env python3
"""Verify incremental patched-tree staging and tamper recovery."""

from pathlib import Path
import subprocess
import tempfile


helper = Path(__file__).resolve().parents[2] / "tools/riftdeck/stage-patched-tree.py"
with tempfile.TemporaryDirectory() as directory:
    root = Path(directory)
    source = root / "source"
    destination = root / "staged"
    source.mkdir()
    (source / "File.java").write_text("original\n")
    patch = root / "patch.diff"
    patch.write_text(
        "--- a/File.java\n+++ b/File.java\n"
        "@@ -1 +1 @@\n-original\n+patched\n"
    )

    def stage():
        subprocess.run(
            ["python3", str(helper), str(source), str(destination), str(patch)],
            check=True,
        )

    stage()
    staged_file = destination / "File.java"
    assert staged_file.read_text() == "patched\n"
    first_mtime = staged_file.stat().st_mtime_ns
    stage()
    assert staged_file.stat().st_mtime_ns == first_mtime

    staged_file.write_text("corrupted\n")
    stage()
    assert staged_file.read_text() == "patched\n"
    marker = destination.with_name(destination.name + ".riftdeck-stage.json")
    marker.write_text("[]")
    stage()
    assert staged_file.read_text() == "patched\n"

    (source / "New.java").write_text("new\n")
    stage()
    assert (destination / "New.java").read_text() == "new\n"
    (source / "New.java").unlink()
    stage()
    assert not (destination / "New.java").exists()

print("PASS: patched Java tree staging, unchanged inputs, and tamper repair")
