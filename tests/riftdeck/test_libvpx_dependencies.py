#!/usr/bin/env python3
"""Repair only relocatable libvpx source paths in generated dependency files."""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
helper = root / 'tools/riftdeck/repair-libvpx-dependencies.py'

with tempfile.TemporaryDirectory(prefix='riftdeck-libvpx-deps-') as directory:
    base = Path(directory)
    source = base / 'new-root/src/libvpx'
    build = base / 'build/libvpx'
    (source / 'vpx').mkdir(parents=True)
    build.mkdir(parents=True)
    (source / 'vpx/vpx_codec.h').write_text('header\n')
    depfile = build / 'vpx_config.c.d'
    depfile.write_text(
        'vpx_config.c.o vpx_config.c.d: vpx_config.c \\\n'
        '  /old-root/src/libvpx/vpx/vpx_codec.h \\\n'
        '  /old-root/src/libvpx/vpx/deleted.h \\\n'
        '  /opt/android-ndk/include/stddef.h\n')

    result = subprocess.run(
        ['python3', str(helper), str(build), str(source)],
        check=True, text=True, capture_output=True)
    contents = depfile.read_text()
    assert str(source / 'vpx/vpx_codec.h') in contents, contents
    assert '/old-root/src/libvpx/' not in contents, contents
    assert '/opt/android-ndk/include/stddef.h' in contents, contents
    assert 'Repaired 2 relocated or removed' in result.stdout, result.stdout

    result = subprocess.run(
        ['python3', str(helper), str(build), str(source)],
        check=True, text=True, capture_output=True)
    assert not result.stdout, result.stdout

print('PASS: libvpx dependency paths relocate without changing unrelated inputs')
