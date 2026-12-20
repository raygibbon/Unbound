#!/usr/bin/env python3
"""Stage checksum-identified dependency sources and validate cached trees."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import shutil

archive, expected, source, build = Path(sys.argv[1]), sys.argv[2], Path(sys.argv[3]), Path(sys.argv[4])
excluded = set(sys.argv[5:])


def tree_fingerprint(directory):
    entries = []
    for path in sorted(directory.rglob("*")):
        relative = path.relative_to(directory).as_posix()
        if relative in {".riftdeck-extracted", ".riftdeck-integrity"} | excluded:
            continue
        if path.is_symlink():
            description = {"kind": "symlink", "target": os.readlink(path)}
        elif path.is_dir():
            description = {"kind": "directory"}
        elif path.is_file():
            hasher = hashlib.sha256()
            with path.open("rb") as stream:
                for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                    hasher.update(chunk)
            description = {
                "kind": "file",
                "mode": path.stat().st_mode & 0o777,
                "sha256": hasher.hexdigest(),
            }
        else:
            description = {"kind": "other"}
        entries.append((relative, description))
    payload = json.dumps(entries, separators=(",", ":"), sort_keys=True)
    return hashlib.sha256(payload.encode()).hexdigest()


def write_integrity(directory, fingerprint):
    integrity = directory / ".riftdeck-integrity"
    temporary = integrity.with_suffix(".tmp")
    temporary.write_text(fingerprint + "\n", encoding="utf-8")
    os.replace(temporary, integrity)


hash_value = hashlib.sha256()
with archive.open('rb') as f:
    for chunk in iter(lambda: f.read(1024 * 1024), b''):
        hash_value.update(chunk)
if hash_value.hexdigest() != expected:
    sys.exit('Dependency archive checksum mismatch: ' + str(archive))
marker = source / '.riftdeck-extracted'
if marker.is_file() and marker.read_text().strip() == expected:
    actual_tree = tree_fingerprint(source)
    integrity = source / '.riftdeck-integrity'
    if not integrity.is_file():
        write_integrity(source, actual_tree)
        print('Dependency integrity baseline recorded: ' + source.name)
        sys.exit(0)
    if integrity.read_text(encoding="utf-8").strip() == actual_tree:
        print('Dependency snapshot unchanged: ' + source.name)
        sys.exit(0)
    print('Dependency source cache miss: staged tree changed for ' + source.name)
source.parent.mkdir(parents=True, exist_ok=True)
tmp = Path(tempfile.mkdtemp(prefix='.' + source.name + '-', dir=source.parent))
try:
    subprocess.run(['tar', '-xzf', str(archive.resolve()), '-C', str(tmp), '--strip-components=1'], check=True)
    (tmp / '.riftdeck-extracted').write_text(expected + '\n')
    write_integrity(tmp, tree_fingerprint(tmp))
    for old in (source, build):
        if old.exists() or old.is_symlink():
            n = 1
            while old.with_name(old.name + '.previous-' + str(n)).exists():
                n += 1
            old.rename(old.with_name(old.name + '.previous-' + str(n)))
    tmp.rename(source)
    print('Staged dependency: ' + source.name + ' ' + expected)
finally:
    if tmp.exists():
        shutil.rmtree(tmp)
