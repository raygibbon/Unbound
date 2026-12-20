#!/usr/bin/env python3
"""Check that launcher layout tokens and native CVAR names/defaults agree."""
from pathlib import Path
import re
root = Path(__file__).resolve().parents[2]
native = (root / 'src/riftdeck/rift_touch.cpp').read_text()
java = (root / 'android/app/src/main/java/org/riftdeck/app/TouchLayout.java').read_text()
view = (root / 'android/app/src/main/java/org/riftdeck/app/TouchLayoutView.java').read_text()
roles = re.findall(r'TOUCH_POSITION\((\w+),\s*([.\d]+)f,\s*([.\d]+)f\)', native)
names = re.search(r'NAMES = \{([^}]+)\}', java).group(1)
java_names = re.findall(r'"(\w+)"', names)
def values(name):
    text = re.search(name + r' = \{([^}]+)\}', java).group(1)
    return [int(x.strip()) for x in text.split(',')]
assert [x[0] for x in roles] == java_names
assert [round(float(x[1]) * 1000) for x in roles] == values('DEFAULT_X')
assert [round(float(x[2]) * 1000) for x in roles] == values('DEFAULT_Y')
layout = re.search(r'g_layout\[NUM_ROLES\] = \{(.*?)\n\};', native, re.S).group(1)
radii = [float(x) for x in re.findall(r'\{0\.\d+f,\s*0\.\d+f,\s*(0\.\d+)f', layout)]
preview = re.search(r'RADII = \{([^}]+)\}', view).group(1)
assert radii == [float(x.strip().removesuffix('f')) for x in preview.split(',')]
options = (root / 'android/app/src/main/java/org/riftdeck/app/TouchOptions.java').read_text()
launcher = (root / 'android/app/src/main/java/org/riftdeck/app/LauncherActivity.java').read_text()
physical = (root / 'android/app/src/main/java/org/riftdeck/app/PhysicalBindings.java').read_text()
assert 'CVAR(Bool, touch_swap_strafe_aim, false, CVAR_ARCHIVE | CVAR_GLOBALCONFIG)' in native
assert '+touch_swap_strafe_aim' in options
assert 'touch.swap_strafe_aim' in launcher
assert 'swap_strafe_aim' not in physical
# Physical controller isolation: swap flag must only affect touch axis routing.
for line in native.splitlines():
    if 'swap_strafe_aim' in line.lower():
        assert 'physical' not in line.lower(), line
print('PASS: launcher and native touch layout contract')
