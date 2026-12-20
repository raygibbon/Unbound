#!/usr/bin/env python3
"""Generate the bundled Tabler atlas offline with CairoSVG 2.8.2 and Pillow 11.1.0."""
from io import BytesIO
from pathlib import Path
import cairosvg
from PIL import Image

root = Path(__file__).resolve().parents[2]
names = ('current-location', 'crosshair', 'hand-click', 'refresh', 'arrow-bar-up',
         'arrow-bar-down', 'arrows-exchange', 'chevron-left', 'chevron-right',
         'map', 'backpack', 'player-pause', 'menu-2', 'check', 'arrow-back-up',
         'run', 'settings', 'eye', 'eye-off', 'device-gamepad-2', 'weapon-switch')
size, columns = 96, 5
atlas = Image.new('RGBA', (size * columns, size * ((len(names) + columns - 1) // columns)))
for index, name in enumerate(names):
    svg_dir = 'assets/riftdeck' if name == 'weapon-switch' else 'assets/tabler/outline'
    svg = (root / svg_dir / (name + '.svg')).read_text(encoding='utf-8')
    svg = svg.replace('stroke="currentColor"', 'stroke="white"')
    png = cairosvg.svg2png(bytestring=svg.encode('utf-8'), output_width=size, output_height=size)
    atlas.paste(Image.open(BytesIO(png)).convert('RGBA'), ((index % columns) * size, (index // columns) * size))
atlas.save(root / 'wadsrc/static/textures/rdtabler.png', optimize=False)
android_atlas = root / 'android/app/src/main/res/drawable-nodpi/rdtabler.png'
android_atlas.parent.mkdir(parents=True, exist_ok=True)
atlas.save(android_atlas, optimize=False)
