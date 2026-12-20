#!/usr/bin/env python3
"""The APK verifier must reject incomplete or ambiguous ZIP packages."""
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

root = Path(__file__).resolve().parents[2]
verifier = root / 'tools/riftdeck/verify-android-apk.py'
with tempfile.TemporaryDirectory() as temp:
    apk = Path(temp) / 'bad.apk'
    with zipfile.ZipFile(apk, 'w') as out:
        out.writestr('assets/engine/uzdoom.pk3', b'fixture')
    result = subprocess.run([sys.executable, str(verifier), str(apk), '--ndk', temp,
                             '--apksigner', '/bin/true'], capture_output=True, text=True)
    assert result.returncode != 0 and 'Missing libraries or engine assets' in result.stderr
    with zipfile.ZipFile(apk, 'w') as out:
        out.writestr('assets/doom.wad', b'fixture')
    result = subprocess.run([sys.executable, str(verifier), str(apk), '--ndk', temp,
                             '--apksigner', '/bin/true'], capture_output=True, text=True)
    assert result.returncode != 0 and 'Unexpected game or mod archive' in result.stderr
    with zipfile.ZipFile(apk, 'w') as out:
        out.writestr('assets/engine/brightmaps.pk3', b'fixture')
    result = subprocess.run([sys.executable, str(verifier), str(apk), '--ndk', temp,
                             '--apksigner', '/bin/true', '--nonfree-off'], capture_output=True, text=True)
    assert result.returncode != 0 and 'Unexpected game or mod archive' in result.stderr
print('PASS: incomplete APK and unexpected game assets are rejected')
