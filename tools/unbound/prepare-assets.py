#!/usr/bin/env python3
"""Derive launcher artwork from the preserved, approved source PNGs (Pillow)."""
from pathlib import Path
import json
from PIL import Image, ImageDraw
ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'assets/branding'
OUT = ROOT / 'android/app/src/main/assets/unbound'

def save(image, name, size=None):
    dest = OUT / (name + '.png'); dest.parent.mkdir(parents=True, exist_ok=True)
    if size: image = image.resize(size, Image.Resampling.LANCZOS)
    image.save(dest, optimize=True)

def single(src, dest, size):
    with Image.open(SRC / src) as im: save(im, dest, size)

single('unbound-logo.png', 'branding/logo', (1086, 362))
single('InfernalPixelArtLavaFortress.png', 'backgrounds/hellscape', (1086, 362))
single('Darkstonetexture.png', 'textures/stone', (768, 512))
single('GrimyRedRivetedArmorPlating.png', 'textures/red', (887, 444))
single('WeatheredGreenIndustrialMetalPanel.png', 'textures/green', (887, 444))
single('Bevelledmetalframe.png', 'frames/metal', (887, 444))
# Cell boundaries preserve each complete pre-framed card in the source sheets.
for source, names, folder in [
 ('RetroFPSGameCoverGrid.png', ['doom','doom2','tnt','plutonia','heretic','hexen','strife','chex'], 'covers/games'),
 ('ModPacks.png', ['brutal_doom','project_brutality','doom_rpg','raytraced_doom','sigil','ancient_aliens','evilution_2','doom64_remastered'], 'covers/mods')]:
    with Image.open(SRC / source) as im:
        for i, name in enumerate(names):
            x, y = i % 4, i // 4
            box = (round(x * im.width / 4), round(y * im.height / 2), round((x+1) * im.width / 4), round((y+1) * im.height / 2))
            save(im.crop(box), folder + '/' + name, (256, 256))
with Image.open(SRC / 'RetroGrittyGameUIBadgeSet.png') as im:
    for i, name in enumerate(['library','mods','packs','settings','about']):
        badge = im.crop((round(i*im.width/5), 0, round((i+1)*im.width/5), im.height)).resize((216, 362), Image.Resampling.LANCZOS)
        save(badge, 'icons/' + name)
        # The original badges include a label. Crop just the framed pictogram.
        save(badge.crop((7, 58, 210, 252)), 'icons/' + name + '_glyph')
# Unknown games and mods use the supplied Unbound application icon.
fallback = OUT / 'covers/unknown.png'
fallback.parent.mkdir(parents=True, exist_ok=True)
fallback.write_bytes((ROOT / 'assets/unbound/icon.png').read_bytes())
# Android launcher icon: retain the skull emblem at adaptive-icon safe-zone scale.
# This deliberately does not use the wide banner as the launcher icon.
with Image.open(SRC / 'unbound-logo.png') as im:
    skull = im.convert('RGBA').crop((915, 0, 1255, 230)).resize((560, 379), Image.Resampling.NEAREST)
    mask = Image.new('L', skull.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, skull.width - 1, skull.height - 1), radius=40, fill=255)
    fg = Image.new('RGBA', (1024, 1024), (0, 0, 0, 0)); fg.paste(skull, ((1024 - skull.width)//2, (1024 - skull.height)//2), mask)
    legacy = Image.new('RGBA', (1024, 1024), '#200b0b'); legacy.alpha_composite(fg)
    for path, image in [(ROOT / 'assets/unbound/launcher/icon.png', legacy), (ROOT / 'assets/unbound/launcher/foreground.png', fg),
                        (ROOT / 'android/app/src/main/res/drawable-nodpi/unbound_icon.png', legacy), (ROOT / 'android/app/src/main/res/drawable-nodpi/unbound_foreground.png', fg)]:
        path.parent.mkdir(parents=True, exist_ok=True); image.save(path, optimize=True)
manifest = {'version': 1, 'artwork': sorted(str(p.relative_to(OUT)) for p in OUT.rglob('*.png'))}
(OUT / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
