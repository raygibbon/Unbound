#!/usr/bin/env python3
"""Check dependency fingerprints include source, build, toolchain and extra inputs."""
from pathlib import Path
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[2]
HELPER = ROOT / "tools/riftdeck/dependency-fingerprint.py"


with tempfile.TemporaryDirectory(prefix="unbound-dependency-fingerprint-") as directory:
    root = Path(directory)
    source_id = root / ".riftdeck-integrity"
    cache = root / "CMakeCache.txt"
    ndk = root / "source.properties"
    output = root / "libdependency.so"
    extra = root / "include"
    extra.mkdir()
    header = extra / "dependency.h"
    source_id.write_text("source-one\n")
    cache.write_text(
        "CMAKE_BUILD_TYPE:STRING=RelWithDebInfo\n"
        "SDL2_LIBRARY_TEMP:INTERNAL=/tmp/sdl-library\n"
    )
    ndk.write_text("Pkg.Revision = 27.0.12077973\n")
    header.write_text("header-one\n")
    output.write_bytes(b"output")

    def fingerprint():
        return subprocess.check_output(
            [
                "python3",
                str(HELPER),
                str(source_id),
                str(cache),
                str(ndk),
                str(output),
                str(extra),
            ],
            text=True,
        ).strip()

    baseline = fingerprint()
    assert baseline == fingerprint()
    cache.write_text(
        "CMAKE_BUILD_TYPE:STRING=RelWithDebInfo\n"
        "SDL2_LIBRARY_TEMP:INTERNAL=/tmp/another-scratch-value\n"
    )
    assert baseline == fingerprint()
    header.write_text("header-two\n")
    assert baseline != fingerprint()
    header.write_text("header-one\n")
    cache.write_text("CMAKE_BUILD_TYPE:STRING=Release\n")
    assert baseline != fingerprint()
    cache.write_text(
        "CMAKE_BUILD_TYPE:STRING=RelWithDebInfo\n"
        "SDL2_LIBRARY_TEMP:INTERNAL=/tmp/sdl-library\n"
    )
    source_id.write_text("source-two\n")
    assert baseline != fingerprint()
    source_id.write_text("source-one\n")
    ndk.write_text("Pkg.Revision = 28.0.0\n")
    assert baseline != fingerprint()

print("PASS: dependency output fingerprints cover configured inputs")
