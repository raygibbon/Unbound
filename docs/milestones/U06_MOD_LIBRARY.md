# U06: Frontend redesign / mod library

Status: IN PROGRESS (not complete)

## 2026-12-20 — Usability/content-management/pack-builder increment

### Implemented
- Preserved Classic Inferno theme/assets (logo/hellscape header, metal frames, textures, green Play button, original colours/fonts, appearance options).
- Library (default, full-width): combined search + view/size controls with responsive filter row; grid/list/carousel view modes; adjustable artwork size; alphabetical sort by friendly title (recent sort for Recently Played); favourites/recently played/tag collection filter; scroll position preserved on re-render/selection; consistent card dimensions/selection border highlight.
- Contextual options (games): Play, Configure, Mods/load order, Save as game pack, Artwork, Rename, Manage tags, Favourite/unfavourite, Reset configuration, Remove from library.
- Contextual options (packs): Play, Configure, Mods/load order, Edit game pack, Artwork, Rename, Duplicate, Manage tags, Favourite/unfavourite, Edit description, Reset configuration, Export manifest, Delete pack (confirmation).
- Settings reorganized into focused categories: Content Management, Game Pack Builder, Gameplay and Engine, Graphics and Audio, Touch Controls, Controller Configuration, Appearance, Storage and Maintenance, Backup and Restore, About.
- Content Management redesigned: Games/Mods/Folders categories + single Rescan Content action; per-category add actions; folder summary; technical ops moved to Storage and Maintenance (storage/duplicates, missing references, restore excluded, rescan/repair, diagnostics). Original files never deleted.
- Game Pack Builder: dedicated builder flow (name, base game, select mods, arrange load order, missing-mod warning, save). Create/edit supported; packs saved to existing GamePackStore and appear immediately in library; launch applies saved base/mods/order/config.
- Artwork: Artwork dialog with preview, Choose Image (system picker, PNG/JPEG/WebP), Restore Default; reuses existing ArtworkOverrides/app-managed storage; updates views.
- Cleanup: removed dead showHome/addGameStrip/showPacksScreen/showContentManager/showAbout; fixed stale numeric section ref; kept named screen constants.

### Validation (automated)
- `sh tools/riftdeck/test-host.sh` — PASS (exit 0).
- `sh tools/riftdeck/build-android.sh` — PASS (exit 0), debug APK built.
- `sh tools/riftdeck/verify-android.sh` — PASS (exit 0). NOT RUN: dynamic library loading, touch behavior, device execution.

### Still required (U06 not complete)
- Import mod from inside pack builder should preserve unsaved builder state (currently warns/requires reopen).
- Drag-and-drop mod ordering (up/down implemented).
- Full Backup and Restore workflow beyond pack manifest export/import.
- Controller-focus audit across all screens and in-game overlay simplification/completion (native overlay unchanged).
- Further LauncherActivity decomposition into focused screens/components.
- Regression tests for card dimensions/layout/navigation/pack workflows/artwork persistence/controller nav.
- Physical-device testing NOT RUN (deferred).

No destructive migration; existing saves/packs/settings/content IDs preserved.
