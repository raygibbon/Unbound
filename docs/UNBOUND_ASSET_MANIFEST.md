# Unbound artwork inventory

Originals remain in `assets/branding/`. Run `python3 tools/unbound/prepare-assets.py` (Pillow required on the build host) to regenerate `android/app/src/main/assets/unbound/manifest.json` and the PNGs beside it. The original reference and typography images are not runtime screens or fonts. The supplied assets contain background art as part of their composition; no automatic background removal is applied. All assets should preserve aspect ratio. Use filtered scaling for backgrounds, nearest-neighbour where pixel artwork benefits from it. The frame source has a transparent centre; the renderer uses the supplied border in scalable segments.

| Original | Dimensions | Purpose | Derived location | Transparency / status |
|---|---:|---|---|---|
| unbound-logo.png | 2172 × 724 | Header branding | branding/logo.png | Source RGBA; derived RGBA |
| unbound-ui-reference.png | 1672 × 941 | Visual reference only | Original only | Opaque; never interactive |
| Darkstonetexture.png | 1536 × 1024 | Background surface | textures/stone.png | Opaque; controlled scaling |
| Bevelledmetalframe.png | 1774 × 887 | Panel frame | frames/metal.png | RGBA source; scalable frame renderer in use |
| GrimyRedRivetedArmorPlating.png | 1774 × 887 | Selected controls | textures/red.png | Opaque |
| WeatheredGreenIndustrialMetalPanel.png | 1774 × 887 | Primary action | textures/green.png | Opaque |
| InfernalPixelArtLavaFortress.png | 2172 × 724 | Header backdrop | backgrounds/hellscape.png | Opaque |
| RetroPixelFontUIShowcase.png | 1774 × 887 | Typography reference only | Original only | RGBA; not a font |
| RetroFPSGameCoverGrid.png | 1774 × 887 | Eight game cards | covers/games/*.png | Opaque; cropped cells |
| RetroGrittyGameUIBadgeSet.png | 2172 × 724 | Five navigation badges | icons/*.png | RGBA; cropped cells |
| ModPacks.png | 1774 × 887 | Eight mod cards | covers/mods/*.png | Opaque; cropped cells; no compatibility implied |

Runtime integration is tracked in `UNBOUND_IMPLEMENTATION_STATUS.md`; generating an image does not imply that its screen or behavior is implemented. The generated manifest is an inventory, not a claim of supported game identity.

Continuation: the eight game crops, eight mod crops and five navigation crops were visually inspected together. They retain baked-in frames and backgrounds. `covers/unknown.png` uses the supplied `assets/unbound/icon.png` for unknown identities. The approved artwork was supplied by the user; a separate redistribution licence has not been established. Logo, hellscape, stone, green panel, navigation badges, known-filename covers and fallback are used by the initial launcher; red texture and metal frame still require proper integration. The cover mapping is preliminary and must not be interpreted as compatibility validation.

Pixelify Sans is bundled unmodified from the [upstream project](https://github.com/eifetx/Pixelify-Sans) at commit `39df74aba80df8157546034b878e8be1eb565ced`; the SIL Open Font License is included beside the font. SHA-256: `9ba86cd010a4de309d263ceff8e8044092c9db7efda869620cb9ff1c4389e8a5`. The original supplied font image remains a reference.
