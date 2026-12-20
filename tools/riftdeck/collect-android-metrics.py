#!/usr/bin/env python3
"""Bounded, read-only Android diagnostics. Raw dumps are not a gameplay benchmark."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import time

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--output', required=True, type=Path, help='New JSONL output file')
parser.add_argument('--samples', type=int, default=1)
parser.add_argument('--interval', type=int, default=5, help='Seconds between samples')
parser.add_argument('--adb', default=os.environ.get('ADB', 'adb'))
args = parser.parse_args()
if not (1 <= args.samples <= 360 and 1 <= args.interval <= 60 and (args.samples - 1) * args.interval <= 1800):
    parser.error('Use 1–360 samples, 1–60 second intervals and at most 30 minutes')

def collect(*command):
    try:
        result = subprocess.run([args.adb, 'shell', *command], capture_output=True, text=True, timeout=15)
        return {'exit_code': result.returncode, 'stdout': result.stdout, 'stderr': result.stderr}
    except (OSError, subprocess.TimeoutExpired) as exc:
        return {'exit_code': None, 'error': str(exc)}

# Exclusive creation avoids overwriting existing evidence.
with args.output.open('x', encoding='utf-8') as output:
    output.write(json.dumps({'kind': 'metadata', 'package': 'org.riftdeck.app',
                             'note': 'Raw Android dumps; gfxinfo is not proof of engine frame pacing or audible audio.'}) + '\n')
    for index in range(args.samples):
        sample = {'kind': 'sample', 'index': index, 'monotonic_seconds': time.monotonic(),
                  'engine_pid': collect('pidof', 'org.riftdeck.app:engine'),
                  'memory': collect('dumpsys', 'meminfo', 'org.riftdeck.app:engine'),
                  'gfxinfo': collect('dumpsys', 'gfxinfo', 'org.riftdeck.app', 'framestats'),
                  'thermal': collect('dumpsys', 'thermalservice')}
        output.write(json.dumps(sample) + '\n'); output.flush()
        if index + 1 < args.samples: time.sleep(args.interval)
print('Collected raw diagnostics; interpret failures and device/gameplay acceptance separately.')
