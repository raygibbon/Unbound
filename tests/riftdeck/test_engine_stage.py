#!/usr/bin/env python3
"""Verify narrow, incremental staging without an Android toolchain."""

import pathlib
import subprocess
import tempfile


helper = pathlib.Path(__file__).resolve().parents[2] / "tools/riftdeck/stage-android-engine.py"

with tempfile.TemporaryDirectory() as directory:
    base = pathlib.Path(directory)
    repo, work = base / "repo", base / "work"
    (repo / "patches/android").mkdir(parents=True)
    (repo / "src").mkdir()
    source = repo / "src/engine.c"
    source.write_text("original\n")
    (repo / "CONTRIBUTORS").write_text("native package metadata\n")
    patch = repo / "patches/android/0001.patch"
    patch.write_text(
        "--- a/src/engine.c\n+++ b/src/engine.c\n"
        "@@ -1 +1 @@\n-original\n+patched\n"
    )
    subprocess.run(["git", "init", "-q", str(repo)], check=True)
    subprocess.run(["git", "-C", str(repo), "add", "."], check=True)

    def stage():
        subprocess.run(["python3", str(helper), str(repo), str(work)], check=True)

    def sentinel(label):
        build = work / "build/engine-android"
        build.mkdir(parents=True, exist_ok=True)
        path = build / "sentinel"
        path.write_text(label)
        return path

    stage()
    staged_source = work / "engine-stage/src/engine.c"
    marker = work / "engine-stage/.riftdeck-staged"
    assert staged_source.read_text() == "patched\n"
    assert (work / "engine-stage/CONTRIBUTORS").read_text() == "native package metadata\n"
    first_fingerprint = marker.read_text()
    first_mtime = staged_source.stat().st_mtime_ns
    marker_mtime = marker.stat().st_mtime_ns
    build_sentinel = sentinel("preserve")

    generated_resource = work / "engine-stage/wadsrc/static/language.csv"
    generated_resource.parent.mkdir(parents=True, exist_ok=True)
    generated_resource.write_text("generated resource\n")
    stage()
    assert generated_resource.read_text() == "generated resource\n"
    assert marker.read_text() == first_fingerprint

    # Unrelated documentation, launcher, and artwork do not affect engine staging.
    (repo / "docs").mkdir()
    (repo / "docs/build.md").write_text("documentation\n")
    (repo / "libraries/docs").mkdir(parents=True)
    (repo / "libraries/docs/notes.rst").write_text("library documentation\n")
    (repo / "libraries/README.md").write_text("library readme\n")
    (repo / "android/app/src/main/java").mkdir(parents=True)
    (repo / "android/app/src/main/java/Launcher.java").write_text("launcher\n")
    (repo / "assets").mkdir()
    (repo / "assets/icon.png").write_bytes(b"artwork")
    stage()
    assert marker.read_text() == first_fingerprint
    assert marker.stat().st_mtime_ns == marker_mtime
    assert staged_source.stat().st_mtime_ns == first_mtime
    assert not (work / "engine-stage/libraries/docs/notes.rst").exists()
    assert not (work / "engine-stage/libraries/README.md").exists()
    assert build_sentinel.read_text() == "preserve"

    # Patch metadata changes do not change the native tree identity.
    patch.write_text(
        patch.read_text()
        .replace("--- a/src/engine.c", "--- a/src/engine.c\tmetadata")
        .replace("+++ b/src/engine.c", "+++ b/src/engine.c\tmetadata")
    )
    stage()
    assert marker.read_text() == first_fingerprint
    assert staged_source.stat().st_mtime_ns == first_mtime

    # Damaged staged content is restored without rotating the CMake cache.
    staged_source.write_text("tampered\n")
    stage()
    assert staged_source.read_text() == "patched\n"
    assert build_sentinel.read_text() == "preserve"

    # New and removed source files update the tree in place.
    new_source = repo / "src/new.c"
    new_source.write_text("new source\n")
    stage()
    assert (work / "engine-stage/src/new.c").read_text() == "new source\n"
    assert build_sentinel.read_text() == "preserve"
    new_source.unlink()
    stage()
    assert not (work / "engine-stage/src/new.c").exists()
    assert build_sentinel.read_text() == "preserve"

    # Patch changes update only affected staged content.
    patch.write_text(patch.read_text().replace("+patched", "+repatched"))
    stage()
    assert staged_source.read_text() == "repatched\n"
    assert build_sentinel.read_text() == "preserve"

    # Removing a patch restores the source; deleting a tracked input removes it.
    patch.unlink()
    stage()
    assert staged_source.read_text() == "original\n"
    source.unlink()
    stage()
    assert not staged_source.exists()
    assert build_sentinel.read_text() == "preserve"

print("PASS: filtered staging, tamper repair, source additions/removals, patches, and cache retention")
