#!/usr/bin/env python3
"""Verify that the selected FluidSynth archive exports ZMusic's referenced API."""
import re
import subprocess
import sys
from pathlib import Path

if len(sys.argv) != 4:
    raise SystemExit('usage: check-fluidlite-api.py ZMUSIC_SOURCE LIBRARY LLVM_NM')
source = Path(sys.argv[1]).read_text(encoding='utf-8')
source = re.sub(r'/\*.*?\*/|//[^\n]*', '', source, flags=re.S)
required = set(re.findall(r'\b((?:new_|delete_)?fluid_[A-Za-z0-9_]+)\s*\(', source))
if not required:
    raise SystemExit('No FluidSynth calls found; source layout may have changed')
output = subprocess.check_output([sys.argv[3], '--defined-only', sys.argv[2]], text=True)
exported = set(re.findall(r'\b(?:T|W)\s+([A-Za-z0-9_]+)', output))
missing = sorted(required - exported)
if missing:
    raise SystemExit('FluidSynth symbols missing: ' + ', '.join(missing))
print(f'FluidSynth archive exports {len(required)} required symbols')
