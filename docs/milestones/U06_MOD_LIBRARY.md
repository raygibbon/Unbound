# U06: Frontend redesign / mod library

Status: IN PROGRESS (substantial UI redesign landed; not fully complete)

## Implemented in this increment (2026-12-20)

- Replaced the legacy "Classic Inferno" launcher shell with a modern dark, Steam Deck-inspired UI while retaining Unbound branding/logo.
- New launcher shell: Home, Library, Game Packs, Content, Settings, About navigation; responsive wide/narrow layout; prominent Play action; contextual details pane.
- Home screen: continue-playing hero, favourites and recently-played strips, quick actions (add folder/file, packs, content manager).
- Game library: artwork-based grid, search, filters (All/Games/Packs/Favourites/Recent), favourites/tags, pack cards, missing-mod indicators, selected-game details.
- Game packs screen: visual pack cards, select/actions, create/import entry points, per-game pack listing, default profile card.
- Content manager: folder/file import actions, rescan, manage folders, storage/duplicate cleanup, restore excluded content, remove missing references, inventory listing/search/filter.
- Settings: categorized sections (gameplay/profile, touch controls, touch layout editor, controller, appearance, storage, advanced) with clear global-vs-per-game/per-pack scope messaging; vertical aiming already exposed in touch/controller settings.
- Touch control editor: profile selection (global or selected game/pack), visual drag positioning, per-control size/opacity/enabled, reset selected/all, live preview.
- In-game overlay: existing native UZDoom/SDL touch overlay retained; no fake Java overlay added. Engine save/load remains engine-side. (Further overlay UX work deferred/needs native integration review.)

## Architecture notes

- Kept existing Java Android frontend and UZDoom integration.
- Added reusable UI helpers (`UiKit`) and modernized `UnboundTheme`; decomposed launcher screen rendering into screen methods.
- No duplicate persistence/content systems; existing repositories/stores remain source of truth.
- No storage scans/expensive work moved onto UI thread beyond existing patterns.
- Preserved app identity, game/pack IDs, saves, and config keys.

## Validation evidence

- Host regression suite: `sh tools/riftdeck/test-host.sh` — PASS (exit 0), includes Java host tests and "PASS: host regression suite".
- Android debug APK build: `sh tools/riftdeck/build-android.sh` — PASS (exit 0), `BUILD SUCCESSFUL`, APK at `android/app/build/outputs/apk/debug/app-debug.apk`.
- APK verification: `sh tools/riftdeck/verify-android.sh` — PASS (exit 0), signature/ARM64 ELF/deps/JNI-SDL exports/resources/source marker verified. Dynamic/device checks NOT RUN.

## Remaining / not yet complete

- List view toggle and explicit sort controls in library (grid + filters/search present).
- Drag-and-drop mod ordering UI (existing reorder flow exists; dedicated DnD not implemented).
- Richer dependency/compatibility metadata surfaced per mod/pack (missing mod warning present).
- Full controller-first focus polish across every new screen (basic D-pad/controller key handling retained).
- In-game overlay does not yet provide a custom Java pause menu with Resume/Save/Load/Return actions; engine/native overlay behavior unchanged.
- Physical-device validation NOT RUN (no device attached in this session).
