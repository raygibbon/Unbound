#!/usr/bin/env python3
"""Fingerprint staged source, CMake configuration, toolchain and extra inputs."""
import hashlib
import json
import os
from pathlib import Path
import stat
import sys


def describe(path: Path) -> dict[str, object]:
    info = path.lstat()
    if stat.S_ISLNK(info.st_mode):
        return {"kind": "symlink", "target": os.readlink(path)}
    if stat.S_ISREG(info.st_mode):
        contents = path.read_bytes()
        if path.name == "CMakeCache.txt":
            # SDL discovery appends this scratch search list on every configure.
            contents = b"\n".join(
                line for line in contents.splitlines()
                if not line.startswith(b"SDL2_LIBRARY_TEMP:")
            )
        digest = hashlib.sha256(contents).hexdigest()
        return {"kind": "file", "mode": info.st_mode & 0o777, "sha256": digest}
    if stat.S_ISDIR(info.st_mode):
        entries = []
        for current, dirs, files in os.walk(path, followlinks=False):
            dirs[:] = sorted(dirs)
            for name in sorted(dirs + files):
                item = Path(current) / name
                entries.append(
                    (item.relative_to(path).as_posix(), describe(item))
                )
        return {"kind": "directory", "entries": entries}
    raise ValueError(f"Unsupported dependency input: {path}")


def main() -> int:
    if len(sys.argv) < 5:
        print(
            "Usage: dependency-fingerprint.py SOURCE_ID CMAKE_CACHE "
            "NDK_PROPERTIES OUTPUT [EXTRA_INPUT ...]",
            file=sys.stderr,
        )
        return 2
    inputs = [Path(value) for value in sys.argv[1:4]]
    output_path = Path(sys.argv[4])
    extras = [Path(value) for value in sys.argv[5:]]
    identity = []
    for path in inputs + extras:
        resolved = path.resolve(strict=True)
        identity.append((str(resolved), describe(resolved)))
    output = str(output_path.resolve(strict=False))
    payload = json.dumps(
        {"inputs": identity, "output": output},
        sort_keys=True,
        separators=(",", ":"),
    ).encode()
    print(hashlib.sha256(payload).hexdigest())
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError) as error:
        print(f"Cannot fingerprint dependency inputs: {error}", file=sys.stderr)
        raise SystemExit(1)
