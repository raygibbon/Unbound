#!/usr/bin/env python3
"""Verify dependency cache misses remove stale outputs before native builds."""
from pathlib import Path
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[2]

with tempfile.TemporaryDirectory(prefix="unbound-dependency-cache-") as directory:
    root = Path(directory)
    work = root / "work"
    source = root / "source"
    build = root / "build"
    ndk = root / "ndk"
    for path in (source, build, ndk):
        path.mkdir()
    (source / ".riftdeck-integrity").write_text("source identity\n")
    (build / "CMakeCache.txt").write_text("configuration=one\n")
    (ndk / "source.properties").write_text("NDK identity\n")
    output = build / "libdependency.a"
    output.write_bytes(b"first build")
    script = """
set -eu
root=$1
work=$2
ndk=$3
source_dir=$4
build_dir=$5
output=$6
. "$root/tools/riftdeck/dependency-cache.sh"
riftdeck_dependency_output_prepare sample "$source_dir" "$build_dir" "$output" file
"""

    def prepare():
        return subprocess.run(
            [
                "sh",
                "-c",
                script,
                "dependency-cache-test",
                str(ROOT),
                str(work),
                str(ndk),
                str(source),
                str(build),
                str(output),
            ],
            capture_output=True,
            text=True,
        )

    def record():
        return subprocess.run(
            [
                "sh",
                "-c",
                script.replace(
                    "riftdeck_dependency_output_prepare sample",
                    "riftdeck_dependency_output_record sample",
                ),
                "dependency-cache-test",
                str(ROOT),
                str(work),
                str(ndk),
                str(source),
                str(build),
                str(output),
            ],
            capture_output=True,
            text=True,
        )

    assert prepare().returncode == 0
    assert record().returncode == 0
    output.write_bytes(b"corrupted output")
    assert prepare().returncode == 0
    assert not output.exists()

    output.write_bytes(b"rebuilt output")
    assert record().returncode == 0
    (build / "CMakeCache.txt").write_text("configuration=two\n")
    assert prepare().returncode == 0
    assert not output.exists()

print("PASS: dependency output corruption and input changes force rebuilds")
