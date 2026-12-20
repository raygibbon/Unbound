#!/usr/bin/env python3
import hashlib
from pathlib import Path
import subprocess
import tarfile
import tempfile

helper = Path(__file__).resolve().parents[2] / 'tools/riftdeck/stage-android-dependency.py'
with tempfile.TemporaryDirectory() as d:
    root = Path(d)
    payload = root / 'payload'; payload.mkdir()
    (payload / 'file').write_text('first')
    archive = root / 'input.tar.gz'
    def pack():
        with tarfile.open(archive, 'w:gz') as t: t.add(payload, arcname='source')
        return hashlib.sha256(archive.read_bytes()).hexdigest()
    source, build = root / 'src/dep', root / 'build/dep'
    def run(digest):
        return subprocess.run(['python3', str(helper), str(archive), digest, str(source), str(build)], capture_output=True)
    key = pack(); assert run(key).returncode == 0
    build.mkdir(parents=True); (build / 'sentinel').write_text('keep')
    assert run(key).returncode == 0 and (build / 'sentinel').exists()
    (source / 'file').write_text('tampered')
    assert run(key).returncode == 0 and (source / 'file').read_text() == 'first'
    assert (root / 'build/dep.previous-1/sentinel').read_text() == 'keep'
    (payload / 'file').write_text('second'); new = pack()
    assert run(key).returncode != 0 and (source / 'file').read_text() == 'first'
    assert run(new).returncode == 0 and (source / 'file').read_text() == 'second'
print('PASS: dependency identity, checksum and cache invalidation')
