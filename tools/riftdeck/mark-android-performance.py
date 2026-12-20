#!/usr/bin/env python3
"""Add a timestamped marker to an active Android capture."""
import argparse
import fcntl
import json
from pathlib import Path
import sys
import time
from datetime import datetime, timezone

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('directory', type=Path)
p.add_argument('label')
a = p.parse_args()
if not a.label.strip() or len(a.label) > 200:
    p.error('label must contain 1–200 characters')
try:
    with (a.directory / 'markers.jsonl').open('a+', encoding='utf-8') as f:
        fcntl.flock(f, fcntl.LOCK_EX)
        if not (a.directory / '.capture-active').is_file():
            raise ValueError('capture is not active')
        f.write(json.dumps({'kind': 'marker', 'utc': datetime.now(timezone.utc).isoformat(timespec='milliseconds'),
                            'host_monotonic_ns': time.monotonic_ns(), 'label': a.label}) + '\n')
        f.flush()
except (OSError, ValueError) as e:
    print('Cannot add marker: ' + str(e), file=sys.stderr)
    sys.exit(1)
print('Marked: ' + a.label)
