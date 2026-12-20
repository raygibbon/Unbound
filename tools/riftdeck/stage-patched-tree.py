#!/usr/bin/env python3
"""Incrementally stage a source tree and apply a deterministic patch."""

import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile


def file_hash(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def manifest(directory):
    entries = {}
    if not directory.exists():
        return entries
    for path in directory.rglob("*"):
        relative = path.relative_to(directory).as_posix()
        if relative == ".riftdeck-stage.json":
            continue
        if path.is_symlink():
            description = {"kind": "symlink", "target": os.readlink(path)}
        elif path.is_dir():
            description = {"kind": "directory"}
        elif path.is_file():
            description = {
                "kind": "file",
                "mode": path.stat().st_mode & 0o777,
                "sha256": file_hash(path),
            }
        else:
            description = {"kind": "other"}
        entries[relative] = description
    return entries


def fingerprint(value):
    data = json.dumps(value, sort_keys=True, separators=(",", ":"))
    return hashlib.sha256(data.encode()).hexdigest()


def remove(path):
    if path.is_dir() and not path.is_symlink():
        shutil.rmtree(path)
    elif path.exists() or path.is_symlink():
        path.unlink()


def sync_tree(source, destination):
    source_entries = manifest(source)
    destination_entries = manifest(destination)
    for relative in sorted(destination_entries.keys() - source_entries.keys(), reverse=True):
        remove(destination / relative)

    for relative, expected in source_entries.items():
        source_path = source / relative
        destination_path = destination / relative
        destination_path.parent.mkdir(parents=True, exist_ok=True)
        if expected["kind"] == "directory":
            if destination_path.is_symlink() or destination_path.exists() and not destination_path.is_dir():
                remove(destination_path)
            destination_path.mkdir(exist_ok=True)
        elif expected["kind"] == "symlink":
            if destination_path.is_symlink() and os.readlink(destination_path) == expected["target"]:
                continue
            if destination_path.exists() or destination_path.is_symlink():
                remove(destination_path)
            destination_path.symlink_to(expected["target"])
        elif expected["kind"] == "file":
            current = None
            if destination_path.is_file() and not destination_path.is_symlink():
                current = {
                    "kind": "file",
                    "mode": destination_path.stat().st_mode & 0o777,
                    "sha256": file_hash(destination_path),
                }
            if current == expected:
                continue
            if destination_path.is_dir() and not destination_path.is_symlink():
                remove(destination_path)
            descriptor, temporary = tempfile.mkstemp(
                prefix=destination_path.name + ".", dir=destination_path.parent
            )
            os.close(descriptor)
            temporary_path = Path(temporary)
            try:
                shutil.copy2(source_path, temporary_path)
                os.replace(temporary_path, destination_path)
            finally:
                temporary_path.unlink(missing_ok=True)


def write_stamp(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    descriptor, temporary = tempfile.mkstemp(prefix=path.name + ".", dir=path.parent)
    try:
        with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
            json.dump(value, stream, sort_keys=True)
            stream.write("\n")
        os.replace(temporary, path)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)


def main():
    if len(sys.argv) not in {4, 5}:
        print(
            "Usage: stage-patched-tree.py SOURCE DESTINATION PATCH [PATCH_ROOT]",
            file=sys.stderr,
        )
        return 2
    source_arg, destination_arg, patch_arg = (Path(value) for value in sys.argv[1:4])
    if destination_arg.is_symlink():
        print("Destination must not be a symlink.", file=sys.stderr)
        return 2
    source, destination, patch_file = (
        source_arg.resolve(),
        destination_arg.absolute(),
        patch_arg.resolve(),
    )
    patch_root = Path(sys.argv[4]).resolve() if len(sys.argv) == 5 else destination
    if not source.is_dir():
        print("Source must be a directory.", file=sys.stderr)
        return 2
    try:
        destination.relative_to(patch_root)
    except ValueError:
        print("Patch root must contain the staged destination.", file=sys.stderr)
        return 2
    marker = destination.with_name(destination.name + ".riftdeck-stage.json")
    source_fingerprint = fingerprint(
        {"source": manifest(source), "patch_sha256": file_hash(patch_file)}
    )
    try:
        cached = json.loads(marker.read_text(encoding="utf-8"))
    except (FileNotFoundError, UnicodeDecodeError, json.JSONDecodeError):
        cached = {}
    if not isinstance(cached, dict):
        cached = {}
    output_fingerprint = fingerprint(manifest(destination))
    if (
        cached.get("source_fingerprint") == source_fingerprint
        and cached.get("output_fingerprint") == output_fingerprint
    ):
        print(f"SDL Java staging unchanged: {destination}")
        return 0

    destination.mkdir(parents=True, exist_ok=True)
    sync_tree(source, destination)
    subprocess.run(
        ["patch", "--batch", "--forward", "-p1", "-i", str(patch_file)],
        cwd=patch_root,
        check=True,
    )
    write_stamp(
        marker,
        {
            "source_fingerprint": source_fingerprint,
            "output_fingerprint": fingerprint(manifest(destination)),
        },
    )
    print(f"Staged SDL Java sources: {destination}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
