#!/usr/bin/env python3
"""Repair stale source paths in generated libvpx Make dependency files."""
from pathlib import Path
import re
import sys

build_dir = Path(sys.argv[1]).resolve()
source_dir = Path(sys.argv[2]).resolve()
dependency = re.compile(r'(?P<path>/[^ \t\r\n:]+/src/libvpx/[^ \t\r\n:]+)')
changed = 0

for depfile in build_dir.rglob('*.d'):
    text = depfile.read_text(errors='surrogateescape')
    replacements = {}
    for match in dependency.finditer(text):
        old_path = match.group('path')
        marker = '/src/libvpx/'
        relative = old_path.split(marker, 1)[1]
        current_path = source_dir / relative
        if old_path != str(current_path):
            replacements[old_path] = str(current_path) if current_path.is_file() else ''
    for old_path, current_path in replacements.items():
        text = text.replace(old_path, current_path)
    if replacements:
        depfile.write_text(text, errors='surrogateescape')
        changed += len(replacements)

if changed:
    print(f'Repaired {changed} relocated or removed libvpx dependency path(s).')
