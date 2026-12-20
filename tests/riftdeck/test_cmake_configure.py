#!/usr/bin/env python3
"""Verify that only CMake's explicit relocated-cache error is retried."""
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
helper = root / 'tools/riftdeck/cmake-configure.sh'

with tempfile.TemporaryDirectory(prefix='riftdeck-cmake-configure-') as directory:
    temp = Path(directory)
    binary = temp / 'bin'
    binary.mkdir()
    calls = temp / 'calls'
    fake_cmake = binary / 'cmake'
    fake_cmake.write_text(
        '#!/bin/sh\n'
        'if [ ! -e "$CMAKE_CALLS" ]; then\n'
        '  : > "$CMAKE_CALLS"\n'
        '  echo "CMake Error: The current CMakeCache.txt directory /new/build is different than the directory /old/build where CMakeCache.txt was created."\n'
        '  exit 1\n'
        'fi\n'
        'echo "configured $*"\n'
    )
    fake_cmake.chmod(0o755)
    env = dict(os.environ, PATH=str(binary) + os.pathsep + os.environ['PATH'],
               CMAKE_CALLS=str(calls))
    result = subprocess.run(
        ['sh', '-c', '. "$1"; shift; riftdeck_cmake_configure "$@"',
         'cmake-test', str(helper), '-S', 'source', '-B', 'build'],
        env=env, text=True, capture_output=True)
    assert result.returncode == 0, result.stderr
    assert result.stdout.count('CMake Error:') == 1, result.stdout
    assert '[CACHE] CMake detected a relocated build tree' in result.stdout, result.stdout
    assert 'configured -S source -B build' in result.stdout, result.stdout
    assert calls.is_file()

    stale_build = temp / 'stale-build'
    stale_build.mkdir()
    (stale_build / 'CMakeCache.txt').write_text(
        'CMAKE_HOME_DIRECTORY:INTERNAL=/old/source\n'
    )
    (stale_build / 'sentinel').write_text('preserve stale tree')
    occupied_archive = temp / 'stale-build.previous-relocated-1'
    occupied_archive.mkdir()
    (occupied_archive / 'sentinel').write_text('preserve earlier archive')
    result = subprocess.run(
        ['sh', '-c', '. "$1"; shift; riftdeck_cmake_configure "$@"',
         'cmake-test', str(helper), '-S', str(temp / 'new-source'),
         '-B', str(stale_build)],
        env=env, text=True, capture_output=True)
    assert result.returncode == 0, result.stderr
    assert '[CACHE] CMake source moved' in result.stdout, result.stdout
    assert (temp / 'stale-build.previous-relocated-2/sentinel').read_text() == \
        'preserve stale tree'
    assert (occupied_archive / 'sentinel').read_text() == 'preserve earlier archive'
    assert not (stale_build / 'sentinel').exists()

    generator_build = temp / 'generator-build'
    generator_build.mkdir()
    (generator_build / 'CMakeCache.txt').write_text(
        'CMAKE_HOME_DIRECTORY:INTERNAL=source\n'
        'CMAKE_GENERATOR:INTERNAL=Unix Makefiles\n'
    )
    (generator_build / 'sentinel').write_text('preserve generator cache')
    calls.unlink()
    generator_env = dict(
        env,
        RIFTDECK_CMAKE_GENERATOR='Ninja',
        RIFTDECK_COMPILER_CACHE='/usr/bin/ccache',
    )
    result = subprocess.run(
        ['sh', '-c', '. "$1"; shift; riftdeck_cmake_configure "$@"',
         'cmake-test', str(helper), '-S', 'source', '-B', str(generator_build)],
        env=generator_env, text=True, capture_output=True)
    assert result.returncode == 0, result.stderr
    assert '[CACHE] CMake generator changed' in result.stdout, result.stdout
    assert 'configured -G Ninja -S source -B ' in result.stdout, result.stdout
    assert '-DCMAKE_C_COMPILER_LAUNCHER=/usr/bin/ccache' in result.stdout, result.stdout
    assert '-DCMAKE_CXX_COMPILER_LAUNCHER=/usr/bin/ccache' in result.stdout, result.stdout
    assert (temp / 'generator-build.previous-generator-1/sentinel').read_text() == \
        'preserve generator cache'

    calls.unlink()
    fake_cmake.write_text(
        '#!/bin/sh\n'
        'echo "CMake Error: unrelated configuration failure"\n'
        'exit 9\n'
    )
    result = subprocess.run(
        ['sh', '-c', '. "$1"; shift; riftdeck_cmake_configure "$@"',
         'cmake-test', str(helper), '-S', 'source', '-B', 'build'],
        env=env, text=True, capture_output=True)
    assert result.returncode == 9, result
    assert '[CACHE] CMake detected a relocated build tree' not in result.stdout, result.stdout

print('PASS: relocated CMake cache retry is specific and errors remain visible')
