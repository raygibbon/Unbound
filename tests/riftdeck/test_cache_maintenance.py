#!/usr/bin/env python3
"""Ensure cache inspection and pruning stay within retired generated trees."""
import fcntl
import os
from pathlib import Path
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[2]
HELPER = ROOT / "tools/riftdeck/cache-maintenance.py"


def run(root, *arguments):
    return subprocess.run(
        ["python3", str(HELPER), "--root", str(root), *arguments],
        capture_output=True,
        text=True,
    )


with tempfile.TemporaryDirectory(prefix="unbound-cache-maintenance-") as directory:
    root = Path(directory) / "cache"
    source = root / "src"
    build = root / "build"
    source.mkdir(parents=True)
    build.mkdir()
    (root / ".android-build.lock").touch()
    stale_source = source / "sdl2.previous-1"
    stale_build = build / "engine-android.previous-relocated-2"
    stale_stage = root / "engine-stage.previous-3"
    active = build / "engine"
    unrelated = source / "notes"
    unrelated_previous = source / "user-cache.previous-1"
    for item in (
        stale_source, stale_build, stale_stage, active, unrelated, unrelated_previous
    ):
        item.mkdir()
        (item / "payload").write_bytes(b"cache")
    outside = Path(directory) / "outside"
    outside.mkdir()
    sentinel = outside / "keep"
    sentinel.write_text("untouched")
    link = build / "engine-android.previous-4"
    link.symlink_to(outside, target_is_directory=True)

    result = run(root, "--prune")
    assert result.returncode == 0, result.stderr
    assert "dry run" in result.stdout
    assert "Prune candidate total:" in result.stdout
    assert stale_source.exists() and stale_build.exists() and stale_stage.exists()
    assert "Skip unsafe previous entry" in result.stdout

    result = run(root, "--prune", "--apply")
    assert result.returncode == 0, result.stderr
    assert not stale_source.exists() and not stale_build.exists() and not stale_stage.exists()
    assert (
        active.exists()
        and unrelated.exists()
        and unrelated_previous.exists()
        and link.is_symlink()
        and sentinel.exists()
    )

    result = run(root, "--apply")
    assert result.returncode != 0 and "--apply requires --prune" in result.stderr
    result = run(root / "missing", "--prune")
    assert result.returncode != 0

    with (root / ".android-build.lock").open() as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        result = run(root)
        assert result.returncode != 0 and "Another Android build" in result.stderr

    root_link = Path(directory) / "cache-link"
    root_link.symlink_to(root, target_is_directory=True)
    result = run(root_link)
    assert result.returncode != 0 and "must not be a symlink" in result.stderr

    parent_link = Path(directory) / "cache-parent-link"
    parent_link.mkdir()
    (parent_link / "src").symlink_to(source, target_is_directory=True)
    (parent_link / "build").mkdir()
    (parent_link / ".android-build.lock").touch()
    result = run(parent_link)
    assert result.returncode != 0 and "Not an Android dependency cache root" in result.stderr

print("PASS: cache inspection, locked dry-run pruning, and bounded deletion")
