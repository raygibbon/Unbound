#!/usr/bin/env python3
"""Check that the bundled theme is usable without relying on Android state."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[2] / 'android/app/src/main/assets/unbound'
theme = json.loads((root / 'theme.json').read_text(encoding='utf-8'))
assert theme['format'] == 1 and theme['name'] == 'Classic Inferno'
assert len(theme['games']) == 8 and len(theme['mods']) == 8
for section in ('assets', 'games', 'mods'):
    for name, path in theme[section].items():
        parts = Path(path).parts
        assert path and not path.startswith('/') and '..' not in parts, (section, name, path)
        assert (root / (path + '.png')).is_file(), (section, name, path)
assert (root / theme['font']['asset']).is_file()
assert (root / 'fonts/OFL.txt').is_file()
for glyph in ('library', 'mods', 'packs', 'settings', 'about'):
    assert (root / ('icons/' + glyph + '_glyph.png')).is_file()
for key in ('left', 'top', 'right', 'bottom'):
    assert 0 < theme['frame'][key] < 512
for value in theme['dimensions'].values():
    assert 0 < value <= 512
print('PASS: Classic Inferno manifest and referenced artwork')
