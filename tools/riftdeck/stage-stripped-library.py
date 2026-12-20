#!/usr/bin/env python3
"""Stage a stripped native library only when its input or output changes."""

import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile


def digest(path):
    value = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            value.update(chunk)
    return value.hexdigest()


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
    if len(sys.argv) != 5:
        print(
            "Usage: stage-stripped-library.py SOURCE DESTINATION STAMP STRIP_TOOL",
            file=sys.stderr,
        )
        return 2
    source, destination, stamp, strip_tool = map(Path, sys.argv[1:])
    if not source.is_file():
        print(f"Native library input is missing: {source}", file=sys.stderr)
        return 1
    input_hash = digest(source)
    try:
        cached = json.loads(stamp.read_text(encoding="utf-8"))
    except (FileNotFoundError, UnicodeDecodeError, json.JSONDecodeError):
        cached = {}
    if not isinstance(cached, dict):
        cached = {}
    if (
        destination.is_file()
        and not destination.is_symlink()
        and cached.get("input_sha256") == input_hash
        and cached.get("output_sha256") == digest(destination)
    ):
        print(f"Native library staging unchanged: {destination.name}")
        return 0

    destination.parent.mkdir(parents=True, exist_ok=True)
    descriptor, temporary = tempfile.mkstemp(prefix=destination.name + ".", dir=destination.parent)
    os.close(descriptor)
    try:
        shutil.copy2(source, temporary)
        subprocess.run([str(strip_tool), "--strip-debug", temporary], check=True)
        output_hash = digest(Path(temporary))
        os.replace(temporary, destination)
        write_stamp(
            stamp,
            {"input_sha256": input_hash, "output_sha256": output_hash},
        )
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)
    print(f"Staged stripped native library: {destination.name}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
