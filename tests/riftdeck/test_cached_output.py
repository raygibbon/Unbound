#!/usr/bin/env python3
"""Verify output-cache hits and rebuild triggers."""

from pathlib import Path
import subprocess
import tempfile


helper = Path(__file__).resolve().parents[2] / "tools/riftdeck/cache-output.py"
with tempfile.TemporaryDirectory() as directory:
    root = Path(directory)
    stamp = root / "cache/output.json"
    output = root / "libvpx.a"
    output.write_bytes(b"archive bytes")
    archive_tool = root / "archive-tool"
    archive_tool.write_text("#!/bin/sh\nprintf 'member\\n'\n")
    archive_tool.chmod(0o755)

    def run(mode, fingerprint="fingerprint"):
        return subprocess.run(
            [
                "python3",
                str(helper),
                mode,
                str(stamp),
                fingerprint,
                str(output),
                str(archive_tool),
            ],
            capture_output=True,
            text=True,
        )

    assert run("record").returncode == 0
    assert run("check").returncode == 0
    assert run("check", "changed-inputs").returncode == 1
    stamp.write_text("[]")
    assert run("check").returncode == 1
    assert run("record").returncode == 0
    output.write_bytes(b"corrupted archive")
    assert run("check").returncode == 1
    assert run("record").returncode == 0
    archive_tool.write_text("#!/bin/sh\nexit 1\n")
    assert run("check").returncode == 1

    readelf = root / "readelf"
    readelf.write_text(
        "#!/bin/sh\nprintf 'Class: ELF64\\nMachine: AArch64\\n'\n"
    )
    readelf.chmod(0o755)
    shared = root / "libdependency.so"
    shared.write_bytes(b"ELF test")
    elf_stamp = root / "cache/libdependency.json"

    def run_elf(mode):
        if mode == "validate":
            args = ["validate", str(shared), f"elf:{readelf}"]
        else:
            args = [
                mode,
                str(elf_stamp),
                "elf-inputs",
                str(shared),
                f"elf:{readelf}",
            ]
        return subprocess.run(
            ["python3", str(helper), *args],
            capture_output=True,
            text=True,
        )

    assert run_elf("validate").returncode == 0
    assert run_elf("record").returncode == 0
    assert run_elf("check").returncode == 0
    shared.write_bytes(b"corrupted ELF")
    assert run_elf("check").returncode == 1
    readelf.write_text("#!/bin/sh\nexit 1\n")
    assert run_elf("validate").returncode == 1

    host_tool = root / "host-tool"
    host_tool.write_text("#!/bin/sh\nexit 0\n")
    host_tool.chmod(0o755)
    assert subprocess.run(
        ["python3", str(helper), "validate", str(host_tool), "executable"],
        capture_output=True,
        text=True,
    ).returncode == 0
    host_tool.chmod(0o644)
    assert subprocess.run(
        ["python3", str(helper), "validate", str(host_tool), "executable"],
        capture_output=True,
        text=True,
    ).returncode == 1

print("PASS: dependency output fingerprints and corruption detection")
