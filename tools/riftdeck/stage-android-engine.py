#!/usr/bin/env python3
"""Stage only Android engine inputs and preserve incremental build trees."""

from __future__ import annotations

import hashlib
import json
import os
import shutil
import stat
import subprocess
import sys
import tempfile
import time
from pathlib import Path, PurePosixPath


ROOT = (
    Path(sys.argv[1]).resolve()
    if len(sys.argv) > 1
    else Path(__file__).resolve().parents[2]
)
BUILD = (
    Path(sys.argv[2]).resolve()
    if len(sys.argv) > 2
    else ROOT / "build" / "riftdeck-deps"
)
STAGE = BUILD / "engine-stage"
MANIFEST = BUILD / "engine-stage.manifest.json"
MARKER = ".riftdeck-staged"
MANIFEST_VERSION = 2
GENERATED_STAGE_FILES = {
    "wadsrc/static/contributors.txt",
    "wadsrc/static/language.csv",
    "wadsrc/static/meta.xml",
    "wadsrc_extra/static/filter/chex.chex3/language.csv",
    "wadsrc_extra/static/filter/hacx.hacx1/after_iwad/language.csv",
    "wadsrc_extra/static/filter/harmony/language.csv",
    "wadsrc_extra/static/language.csv",
}


def is_engine_input(name: str) -> bool:
    path = PurePosixPath(name)
    parts = path.parts
    if not parts:
        return False
    filename = parts[-1].lower()
    if path.suffix.lower() in {".md", ".rst", ".adoc"}:
        return False
    if filename.startswith(
        ("readme", "license", "copying", "changelog", "contributing", "authors", "news")
    ):
        return False
    if any(part.lower() in {"doc", "docs", "documentation"} for part in parts[:-1]):
        return False
    if name == "CONTRIBUTORS":
        return True
    top = parts[0]
    if name == "CMakeLists.txt" or top in {
        "cmake",
        "src",
        "libraries",
        "wadsrc",
        "wadsrc_bm",
        "wadsrc_extra",
        "wadsrc_lights",
        "wadsrc_widepix",
        "soundfont",
        "fm_banks",
    }:
        return True
    if name == "tools/CMakeLists.txt":
        return True
    if name == "tools/iwyu.imp":
        return True
    return any(
        name.startswith(f"tools/{directory}/")
        for directory in ("lemon", "re2c", "zipdir")
    )


def source_paths() -> list[str]:
    result = subprocess.run(
        [
            "git",
            "-C",
            str(ROOT),
            "ls-files",
            "-z",
            "--cached",
            "--others",
            "--exclude-standard",
        ],
        check=True,
        stdout=subprocess.PIPE,
    )
    paths = []
    for raw_name in result.stdout.split(b"\0"):
        if not raw_name:
            continue
        name = raw_name.decode("utf-8", errors="surrogateescape")
        source = ROOT / name
        if is_engine_input(name) and (source.exists() or source.is_symlink()):
            paths.append(name)
    return sorted(paths)


def android_patches() -> list[Path]:
    directory = ROOT / "patches" / "android"
    if not directory.is_dir():
        return []
    return sorted(path for path in directory.glob("*.patch") if path.is_file())


def file_hash(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def source_fingerprint(paths: list[str], patches: list[Path]) -> str:
    digest = hashlib.sha256()
    digest.update(f"riftdeck-engine-inputs-v{MANIFEST_VERSION}\0".encode())
    for name in paths:
        source = ROOT / name
        digest.update(name.encode("utf-8", errors="surrogateescape") + b"\0")
        if source.is_symlink():
            digest.update(b"symlink\0")
            digest.update(os.readlink(source).encode("utf-8", errors="surrogateescape"))
        else:
            digest.update(b"file\0")
            digest.update(str(stat.S_IMODE(source.stat().st_mode)).encode() + b"\0")
            digest.update(file_hash(source).encode())
        digest.update(b"\0")
    for patch in patches:
        name = patch.relative_to(ROOT).as_posix()
        digest.update(name.encode("utf-8", errors="surrogateescape") + b"\0")
        digest.update(file_hash(patch).encode() + b"\0")
    return digest.hexdigest()


def copy_inputs(paths: list[str], destination: Path) -> None:
    for name in paths:
        source = ROOT / name
        target = destination / name
        target.parent.mkdir(parents=True, exist_ok=True)
        if source.is_symlink():
            target.symlink_to(os.readlink(source))
        else:
            shutil.copy2(source, target)


def apply_android_patches(destination: Path, patches: list[Path]) -> None:
    for patch_file in patches:
        subprocess.run(
            [
                "patch",
                "--batch",
                "--forward",
                "-p1",
                "-i",
                str(patch_file),
            ],
            cwd=destination,
            check=True,
        )


def describe_path(path: Path) -> dict[str, object]:
    if path.is_symlink():
        return {"kind": "symlink", "target": os.readlink(path)}
    if path.is_file():
        return {
            "kind": "file",
            "mode": stat.S_IMODE(path.stat().st_mode),
            "sha256": file_hash(path),
        }
    return {"kind": "other"}


def tree_manifest(directory: Path) -> dict[str, dict[str, object]]:
    entries: dict[str, dict[str, object]] = {}
    if not directory.exists():
        return entries
    for path in directory.rglob("*"):
        if path == directory / MARKER or path.is_dir() and not path.is_symlink():
            continue
        relative = path.relative_to(directory).as_posix()
        if relative not in GENERATED_STAGE_FILES:
            entries[relative] = describe_path(path)
    return entries


def tree_fingerprint(entries: dict[str, dict[str, object]]) -> str:
    serialized = json.dumps(entries, sort_keys=True, separators=(",", ":"))
    return hashlib.sha256(serialized.encode()).hexdigest()


def read_manifest() -> dict[str, object] | None:
    try:
        value = json.loads(MANIFEST.read_text(encoding="utf-8"))
    except FileNotFoundError:
        return None
    except json.JSONDecodeError:
        return None
    if not isinstance(value, dict) or value.get("version") != MANIFEST_VERSION:
        return None
    return value


def safe_parent(directory: Path, relative: str) -> Path:
    parent = directory
    for part in PurePosixPath(relative).parts[:-1]:
        parent = parent / part
        if parent.is_symlink() or parent.exists() and not parent.is_dir():
            if parent.is_dir() and not parent.is_symlink():
                raise RuntimeError(f"Unexpected non-directory in staging path: {parent}")
            parent.unlink()
        parent.mkdir(exist_ok=True)
    return directory / relative


def remove_entry(path: Path) -> None:
    if path.is_dir() and not path.is_symlink():
        path.rmdir()
    elif path.exists() or path.is_symlink():
        path.unlink()


def sync_tree(expected: Path, actual: Path) -> None:
    actual.mkdir(parents=True, exist_ok=True)
    expected_entries = tree_manifest(expected)
    actual_entries = tree_manifest(actual)

    for relative in sorted(actual_entries.keys() - expected_entries.keys(), reverse=True):
        remove_entry(actual / relative)

    for relative, description in expected_entries.items():
        target = safe_parent(actual, relative)
        if actual_entries.get(relative) == description:
            continue
        source = expected / relative
        if target.exists() or target.is_symlink():
            remove_entry(target)
        target.parent.mkdir(parents=True, exist_ok=True)
        if description["kind"] == "symlink":
            target.symlink_to(os.readlink(source))
        elif description["kind"] == "file":
            with tempfile.NamedTemporaryFile(dir=target.parent, delete=False) as stream:
                temporary = Path(stream.name)
            try:
                shutil.copy2(source, temporary)
                metadata = temporary.stat()
                now = time.time_ns()
                os.utime(temporary, ns=(metadata.st_atime_ns, max(metadata.st_mtime_ns, now)))
                os.replace(temporary, target)
            finally:
                temporary.unlink(missing_ok=True)
        else:
            raise RuntimeError(f"Unsupported engine staging entry: {source}")

    for directory in sorted(
        (path for path in actual.rglob("*") if path.is_dir() and not path.is_symlink()),
        key=lambda path: len(path.parts),
        reverse=True,
    ):
        try:
            directory.rmdir()
        except OSError:
            pass


def atomic_write(path: Path, content: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(
        mode="w", encoding="utf-8", dir=path.parent, delete=False
    ) as stream:
        temporary = Path(stream.name)
        stream.write(content)
        stream.flush()
        os.fsync(stream.fileno())
    try:
        os.replace(temporary, path)
    finally:
        temporary.unlink(missing_ok=True)


def main() -> None:
    BUILD.mkdir(parents=True, exist_ok=True)
    paths = source_paths()
    patches = android_patches()
    fingerprint = source_fingerprint(paths, patches)
    manifest = read_manifest()
    current_entries = tree_manifest(STAGE)
    marker = STAGE / MARKER
    current_output_fingerprint = tree_fingerprint(current_entries)
    if (
        manifest is not None
        and manifest.get("input_fingerprint") == fingerprint
        and manifest.get("entries") == current_entries
    ):
        if (
            not marker.is_file()
            or marker.read_text(encoding="utf-8").strip()
            != manifest.get("output_fingerprint")
        ):
            atomic_write(marker, str(manifest["output_fingerprint"]) + "\n")
        print(f"Android engine stage unchanged: {current_output_fingerprint[:12]}")
        return

    with tempfile.TemporaryDirectory(prefix=".riftdeck-engine-stage-", dir=BUILD) as temporary:
        expected = Path(temporary)
        copy_inputs(paths, expected)
        apply_android_patches(expected, patches)
        expected_entries = tree_manifest(expected)
        sync_tree(expected, STAGE)
        if tree_manifest(STAGE) != expected_entries:
            raise RuntimeError("Android engine staging verification failed")

    output_fingerprint = tree_fingerprint(expected_entries)
    if not marker.is_file() or marker.read_text(encoding="utf-8").strip() != output_fingerprint:
        atomic_write(marker, output_fingerprint + "\n")
    atomic_write(
        MANIFEST,
        json.dumps(
            {
                "version": MANIFEST_VERSION,
                "input_fingerprint": fingerprint,
                "output_fingerprint": output_fingerprint,
                "entries": expected_entries,
            },
            sort_keys=True,
            separators=(",", ":"),
        )
        + "\n",
    )
    print(f"Android engine stage content: {output_fingerprint[:12]}")


if __name__ == "__main__":
    main()
