# U06: Frontend redesign / mod library

Status: IN PROGRESS (not complete)

## 2026-12-20 — UI direction correction (latest)

### Implemented
- Restored original Unbound visual identity (Classic Inferno): stone background, hellscape header, metal-framed panels/buttons, original palette/textures/branding (`UnboundTheme` restored to original aesthetic; new helpers kept for compatibility).
- Simplified launcher to two primary areas: **Library** and **Settings** (removed separate top-level Home/Packs/Content/About nav).
- App opens directly into Library.
- Unified Library: games and saved game packs shown together as launchable artwork cards; filters All/Games/Game Packs/Favourites/Recently Played; search by name/tag; clear selected state; prominent Play action; no import/folder/scan clutter; no individual mods as launchable entries.
- Settings structured into focused categories: Content management, Game pack builder, Gameplay & engine, Controls, Appearance, Advanced (with sub-screens/back navigation).
- Content management moved into Settings (import games/mods, folders, rescan, missing refs, storage/duplicates, inventory).
- Game pack builder accessible from Settings; uses existing pack create/edit/duplicate/import/export/delete flows and preserves pack IDs/saves/config.
- Touch controls/layout editor and controller settings accessible from Settings; touch editor supports profile selection (global or selected game/pack) and live preview.
- Regression fixes: synchronized Play button enabled state across all Play buttons (`playButtons` list); narrow-screen compact action bar keeps Play/Mods/Configure accessible when details panel is hidden; replaced stale numeric section navigation with named screen constants and clamped section handling; updated missing-base pack navigation to Settings.
- Preserved existing Java/UZDoom integration, repositories/stores, pack IDs/saves/config, and app identity.

### Validation (automated)
- `sh tools/riftdeck/test-host.sh` — PASS (exit 0).
- `sh tools/riftdeck/build-android.sh` — PASS (exit 0), debug APK built.
- `sh tools/riftdeck/verify-android.sh` — PASS (exit 0); signature/ARM64/libs/resources/source marker verified. NOT RUN: dynamic library loading, touch behavior, device execution.

### Still required for U06 completion
- Dedicated pack-builder screen workflow with explicit steps (base game -> mods -> drag-and-drop/order controls -> dependency/compatibility validation -> pack settings -> name/artwork/tags -> save) as a single focused flow (current flow uses existing dialogs).
- Drag-and-drop mod ordering UI (controller-compatible ordering exists via existing reorder flow; DnD not implemented).
- Richer dependency/compatibility validation UI for packs/mods.
- In-game overlay simplification/verification (native overlay/engine menus remain; no custom Java pause overlay added).
- Optional list view toggle and explicit sort controls in library.
- Full controller-focus audit and portrait/narrow-screen polish on device.
- Physical-device testing NOT RUN (deferred).

No destructive migration. Existing saves/settings/packs preserved.
