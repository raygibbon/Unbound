#!/usr/bin/env python3
"""Check Android APK packaging and direct ELF dependency closure (no device claims)."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

p = argparse.ArgumentParser()
p.add_argument('apk', type=Path)
p.add_argument('--ndk', type=Path, default=Path(os.environ.get('ANDROID_NDK_HOME', '')))
p.add_argument('--apksigner', required=True, type=Path)
p.add_argument('--nonfree-off', action='store_true', help='Expect the BUILD_NONFREE=OFF resource set')
p.add_argument('--engine-fingerprint', help='Require this staged engine output fingerprint')
a = p.parse_args()
tools = a.ndk / 'toolchains/llvm/prebuilt/linux-x86_64/bin'
readelf, nm = tools / 'llvm-readelf', tools / 'llvm-nm'
def run(*args):
    return subprocess.check_output([str(x) for x in args], text=True, stderr=subprocess.STDOUT)
required_libs = {'libmain.so', 'libriftlaunch.so', 'libSDL2.so', 'libopenal.so', 'libmpg123.so', 'libsndfile.so', 'libomp.so', 'libc++_shared.so'}
resources = {'uzdoom.pk3', 'game_support.pk3', 'lights.pk3', 'uzdoom.sf2'}
if not a.nonfree_off: resources.update({'game_widescreen_gfx.pk3', 'brightmaps.pk3'})
# Public NDK platform libraries available at API 24. Dynamic dlopen calls still
# require separate runtime validation.
platform = {'libc.so', 'libm.so', 'libdl.so', 'liblog.so', 'libandroid.so', 'libOpenSLES.so', 'libGLESv1_CM.so', 'libGLESv2.so', 'libEGL.so', 'libz.so', 'libvulkan.so'}
with zipfile.ZipFile(a.apk) as apk, tempfile.TemporaryDirectory() as tmp:
    names = apk.namelist()
    if len(names) != len(set(names)):
        raise ValueError('APK contains duplicate ZIP entries')
    # Engine resources are the only game archives authorized in an APK.
    # This is a filename/package check, not proof of content licensing.
    for entry in names:
        lower = entry.lower()
        if lower.endswith(('.wad', '.iwad', '.pk3', '.ipk3', '.pk7', '.ipk7', '.deh', '.bex')):
            if entry not in {'assets/engine/' + name for name in resources if name.endswith('.pk3')}:
                raise ValueError('Unexpected game or mod archive in APK: ' + entry)
    libs = {n.rsplit('/', 1)[1]: n for n in names if n.startswith('lib/arm64-v8a/') and n.endswith('.so')}
    missing = required_libs - libs.keys()
    missing_assets = {x for x in resources if 'assets/engine/' + x not in names}
    if missing or missing_assets:
        raise ValueError('Missing libraries or engine assets: ' + str((missing, missing_assets)))
    if any(n.startswith('lib/') and not n.startswith('lib/arm64-v8a/') for n in names):
        raise ValueError('Unexpected native ABI in APK')
    extracted = {}
    for lib, entry in libs.items():
        dest = Path(tmp) / lib
        dest.write_bytes(apk.read(entry))
        extracted[lib] = dest
        header = run(readelf, '-h', dest)
        if 'ELF64' not in header or 'AArch64' not in header:
            raise ValueError(lib + ' is not ARM64 ELF')
        needed = set(re.findall(r'Shared library: \[(.*?)\]', run(readelf, '-d', dest)))
        unresolved = needed - libs.keys() - platform
        if unresolved:
            raise ValueError(lib + ' has unresolved DT_NEEDED: ' + str(sorted(unresolved)))
    for lib, symbol in [('libmain.so', 'SDL_main'), ('libriftlaunch.so', 'Java_org_riftdeck_app_NativeLaunch_buildArgs'),
                        ('libsndfile.so', 'sf_open_virtual'), ('libsndfile.so', 'sf_readf_float'),
                        ('libmpg123.so', 'mpg123_new')]:
        if not re.search(r'\b' + re.escape(symbol) + r'(?:@@?[^\s]+)?$', run(nm, '-D', '--defined-only', extracted[lib]), re.M):
            raise ValueError(lib + ' missing export ' + symbol)
    engine_version = re.search(
        rb'5\.0\.3-riftdeck-engine-([0-9a-f]{12})',
        extracted['libmain.so'].read_bytes(),
    )
    if not engine_version:
        raise ValueError('Engine snapshot version marker missing')
    if a.engine_fingerprint and engine_version.group(1).decode() != a.engine_fingerprint[:12]:
        raise ValueError('APK engine fingerprint does not match the staged engine')
run(a.apksigner, 'verify', a.apk)
print('PASS: APK signature, ARM64 ELF, direct dependencies, JNI/SDL exports, resources and source marker')
print('SHA-256: ' + hashlib.sha256(a.apk.read_bytes()).hexdigest())
print('NOT RUN: dynamic library loading, touch behavior, and device execution')
