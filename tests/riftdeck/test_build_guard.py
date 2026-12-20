#!/usr/bin/env python3
"""Exercise the real Android build guard without compiling an engine."""
import fcntl
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
guard = root / 'tools/riftdeck/build-guard.sh'
with tempfile.TemporaryDirectory(prefix='unbound-build-guard-') as directory:
    env = dict(os.environ, TEST_BUILD_DIR=directory)
    env.pop('RIFTDECK_BUILD_LOCK_DIR', None)
    def run(minimum):
        e = dict(env, RIFTDECK_MIN_FREE_MIB=minimum)
        return subprocess.run(['sh', '-c', '. "$1"; work=$TEST_BUILD_DIR; riftdeck_build_lock && riftdeck_check_build_space', 'guard-test', str(guard)], env=e, text=True, capture_output=True)
    result = run('0')
    assert result.returncode == 0, result.stderr
    nested = subprocess.run(['sh', '-c', ". \"$1\"; work=$TEST_BUILD_DIR; riftdeck_build_lock; sh -c '. \"$1\"; work=$TEST_BUILD_DIR; riftdeck_build_lock' child \"$1\"", 'guard-test', str(guard)], env=env, text=True, capture_output=True)
    assert nested.returncode == 0, nested.stderr
    result = run('999999999')
    assert result.returncode != 0 and 'Insufficient free space' in result.stderr, result.stderr
    result = run('invalid')
    assert result.returncode != 0 and 'non-negative integer' in result.stderr, result.stderr
    with open(Path(directory) / '.android-build.lock', 'w') as locked:
        fcntl.flock(locked, fcntl.LOCK_EX | fcntl.LOCK_NB)
        result = run('0')
        assert result.returncode != 0 and 'Another Android build' in result.stderr, result.stderr
    result = run('0')
    assert result.returncode == 0, result.stderr
print('PASS: Android build disk guard and concurrent build exclusion')
