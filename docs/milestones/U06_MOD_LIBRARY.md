# U06: Frontend redesign / mod library

Status: IN PROGRESS (not complete)

## 2026-12-20 — Launcher layout correction (latest)

### Implemented
- Preserved Classic Inferno theme/assets (logo/hellscape header, metal frames, textures, green Play button, original colours/fonts, appearance options).
- Rebuilt launcher layout: library is default full-width screen; removed permanent left nav sidebar and permanent right details panel; Settings moved to top-right header button; header height reduced; no redundant headings/instructional clutter.
- Unified library grid shows games and saved packs together with filters (All/Games/Game Packs/Favourites/Recently Played) and name/tag search.
- Fixed card rendering: fixed card cell dimensions, consistent artwork proportions, selection indicated by themed border/highlight (no stretched red texture fill), no layout shift on selection, friendly display names instead of raw filenames.
- Compact bottom action bar: selected name/status, favourite toggle, contextual Options, prominent green Play. No duplicated artwork; per-item actions moved to contextual menu.
- Settings opened as dedicated full-width screen with back navigation and focused categories (content management, game pack builder, gameplay/engine, controls, appearance, advanced/storage/diagnostics/about).
- Regression fixes retained: synchronized Play button states, narrow action access, named screen constants, missing-base navigation to Settings.

### Validation (automated)
- `sh tools/riftdeck/test-host.sh` — PASS (exit 0).
- `sh tools/riftdeck/build-android.sh` — PASS (exit 0), debug APK built.
- `sh tools/riftdeck/verify-android.sh` — PASS (exit 0). NOT RUN: dynamic library loading, touch behavior, device execution.

### Still required (U06 not complete)
- Dedicated single-flow game pack builder screen (base game → mods → drag-and-drop/order → compatibility/dependency validation → pack settings → name/artwork/tags → save).
- Drag-and-drop mod ordering UI; richer dependency/compatibility validation.
- Optional list view toggle and explicit sort controls.
- Complete touch layout editor polish and controller focus audit across all screens.
- Simplify/verify in-game overlay (native engine overlay remains; no fake Java pause menu).
- Remove obsolete dead screen code paths; further decompose LauncherActivity.
- Regression tests for card dimensions/layout/navigation/pack workflows.
- Physical-device testing NOT RUN (deferred).

No destructive migration; existing saves/packs/settings/content IDs preserved.
