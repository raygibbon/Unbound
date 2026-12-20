#!/usr/bin/env python3
import json
from pathlib import Path
import subprocess
import tempfile

script = Path(__file__).resolve().parents[2] / 'tools/riftdeck/collect-android-metrics.py'
with tempfile.TemporaryDirectory() as temp:
    root = Path(temp)
    adb = root / 'adb'
    adb.write_text('#!/bin/sh\nprintf "fixture\\n"\n')
    adb.chmod(0o755)
    output = root / 'metrics.jsonl'
    command = ['python3', str(script), '--adb', str(adb), '--output', str(output), '--samples', '1']
    subprocess.run(command, check=True, stdout=subprocess.DEVNULL)
    rows = [json.loads(line) for line in output.read_text().splitlines()]
    assert rows[0]['kind'] == 'metadata' and rows[1]['memory']['exit_code'] == 0
    assert subprocess.run(command, capture_output=True).returncode != 0
    assert subprocess.run(['python3', str(script), '--output', str(root / 'bad'), '--samples', '361'], capture_output=True).returncode != 0
print('PASS: bounded read-only diagnostics and output preservation')
