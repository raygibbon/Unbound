#!/usr/bin/env python3
"""Validate and record a fingerprinted native dependency output."""

import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile


def digest(path: Path) -> str:
    hasher = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            hasher.update(chunk)
    return hasher.hexdigest()


def valid_archive(archive_tool: str, output: Path) -> bool:
    result = subprocess.run(
        [archive_tool, "t", str(output)],
        check=False,
        capture_output=True,
        text=True,
    )
    return result.returncode == 0 and bool(result.stdout.strip())


def valid_output(validator: str, output: Path) -> bool:
    if validator == "file":
        return True
    if validator == "executable":
        return os.access(output, os.X_OK)
    if validator.startswith("elf:"):
        result = subprocess.run(
            [validator[4:], "-h", str(output)],
            check=False,
            capture_output=True,
            text=True,
        )
        return (
            result.returncode == 0
            and "ELF64" in result.stdout
            and "AArch64" in result.stdout
        )
    archive_tool = validator[8:] if validator.startswith("archive:") else validator
    return valid_archive(archive_tool, output)


def main() -> int:
    if len(sys.argv) == 4 and sys.argv[1] == "validate":
        output = Path(sys.argv[2])
        validator = sys.argv[3]
        if output.is_symlink() or not output.is_file() or not valid_output(validator, output):
            print(f"Dependency output is invalid: {output}", file=sys.stderr)
            return 1
        print(f"Dependency output is structurally valid: {output.name}")
        return 0

    if len(sys.argv) != 6 or sys.argv[1] not in {"check", "record"}:
        print(
            "Usage: cache-output.py {check|record} STAMP FINGERPRINT OUTPUT VALIDATOR\n"
            "       cache-output.py validate OUTPUT VALIDATOR",
            file=sys.stderr,
        )
        return 2

    mode, stamp_text, fingerprint, output_text, validator = sys.argv[1:]
    stamp = Path(stamp_text)
    output = Path(output_text)

    if mode == "check":
        try:
            cached = json.loads(stamp.read_text(encoding="utf-8"))
        except (FileNotFoundError, UnicodeDecodeError, json.JSONDecodeError):
            print(f"Dependency output cache miss: no valid stamp for {output.name}")
            return 1
        if not isinstance(cached, dict):
            print(f"Dependency output cache miss: invalid stamp for {output.name}")
            return 1
        if cached.get("validator", validator) != validator:
            print(f"Dependency output cache miss: validator changed for {output.name}")
            return 1
        if cached.get("fingerprint") != fingerprint:
            print(f"Dependency output cache miss: build inputs changed for {output.name}")
            return 1
        if output.is_symlink() or not output.is_file() or cached.get("sha256") != digest(output):
            print(f"Dependency output cache miss: output missing or changed for {output.name}")
            return 1
        if not valid_output(validator, output):
            print(f"Dependency output cache miss: invalid output {output}")
            return 1
        print(f"Dependency output cache hit: {output.name}")
        return 0

    if output.is_symlink() or not output.is_file() or not valid_output(validator, output):
        print(f"Cannot cache invalid dependency output: {output}", file=sys.stderr)
        return 1
    stamp.parent.mkdir(parents=True, exist_ok=True)
    value = {
        "fingerprint": fingerprint,
        "sha256": digest(output),
        "validator": validator,
    }
    descriptor, temporary = tempfile.mkstemp(prefix=stamp.name + ".", dir=stamp.parent)
    try:
        with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
            json.dump(value, stream, sort_keys=True)
            stream.write("\n")
        os.replace(temporary, stamp)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
