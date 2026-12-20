# Final feature milestone: persistent Game Packs

Status: **in progress; not accepted, feature freeze not declared**.

## Baseline

- Branch `feature/android-platform`, starting commit `01661fa977bde7e9542b044630b7fb6719919ffd`; the working tree was clean at the start of this milestone. The immediately preceding quick-settings work is preserved in that commit and remains in progress.
- `sh tools/riftdeck/test-host.sh` passed, including its address/undefined-behavior sanitizer checks. Log: `/tmp/unbound-final-pack-baseline-tests.log`.
- The optimized Android debug build at this revision completed and passed APK verification; candidate SHA-256 `e53d3457ac6d08abd9f5a3dc5e073b0a3bfed42d44294ab4cabef4414034aa5c`. Build success does not establish device runtime correctness.
- The currently installed, previously working S01 APK has SHA-256 `a9f6561d3ee961aaf9ebda72f1d6b4b97d022a298bb9533961250aac4d2f5bd9`. A quick-settings candidate encountered a menu parser error and was replaced with this APK using `adb install -r`; the parser fix is in the source but has not yet been runtime verified.
- The sole connected and authorized device was identified by properties as Xiaomi `24075RP89G`, product `flare`, serial `136026527d84` (Redmi Pad SE 8.7). Subsequent ADB operations for this milestone must explicitly use `-s 136026527d84`.
- Existing packs are UUID-keyed entries in launcher preferences scoped to a base-game identity. They already have ordered mod selections, per-pack audio/frame-cap settings, optional controller-profile overrides and stable per-pack engine/save directories. Their manager supports create, select, rename, duplicate and delete, and retains shared files and saves on deletion. They are not yet first-class Library tiles, lack independent pack artwork and several requested management and recovery features, and their limitations are recorded in `U07_GAME_PACKS.md`.
- Launches already resolve content via `PrivateContent` and the common `startSelectedGame` path. Pack integration must continue through that path and retain the existing profile IDs.

## Implemented and preliminary validation

Existing preference records can be presented as Library tiles with All/Base/Game Pack filters, a save-current-selection action, and pack actions for play, mods, order, configuration, rename, duplicate, artwork and deletion. Pack artwork uses the existing bounded app-private artwork store; bundled artwork can also be selected. Missing base games are shown as needing attention, and a background check marks missing mods. Pack launch still uses `startSelectedGame`, including its private-content materialization and existing per-pack save namespace. Mod changes warn when the pack has existing saves.

On the verified Redmi, an initial candidate built and installed with `adb install -r`. A test-only Freedoom pack appeared in the Library, launched MAP01, created `CodexPackTest.zds` in its UUID-specific save directory, survived rename and restart, and reloaded that save. Duplicating it produced a distinct UUID and no copied save directory. Bundled artwork selection was demonstrated. Screenshots captured and inspected locally include `/tmp/unbound-final-pack-library-created.png`, `/tmp/unbound-final-pack-freedoom-map.png`, `/tmp/unbound-final-pack-load.png` and `/tmp/unbound-final-pack-bundled-art.png`; these are evidence of those particular screens only. The test pack and its test save are currently retained.

A separate test pack copied the existing Doom II manual selection, added the already imported `SANDY.wad`, and used the touch reorder dialog to place it before `brutal22test6.pk3`. A normal Library launch logged the same order and direct `files/launch-content/content/<sha256>/...` paths for the IWAD and both mods, with an independent UUID-specific save directory. The engine reached gameplay; screenshots are `/tmp/unbound-final-pack-mod-order.png` and `/tmp/unbound-final-pack-sandy-gameplay.png`. This was a stationary functional test, not a manual combat or performance comparison.

Custom-art import exposed an existing zero thumbnail-sample-size crash. The immediately preceding working S01 APK was restored with `adb -s 136026527d84 install -r`, then a corrected candidate was built, verified and installed in place. The host sampling regression and the `ArtworkOverridesTest` Android instrumentation test passed. After the test-owned source image was removed from shared Download storage, the app restarted and displayed the copied private artwork (`/tmp/unbound-final-pack-art-fixed.png`). The first instrumentation invocation stalled without test output; a subsequent explicitly targeted invocation passed. No other device was used during this milestone.

## Remaining work

The requested complete editor, independent controller-profile assignments, versioned migration, missing-content relinking, comprehensive multi-mod/device scenarios, manual-versus-pack performance comparison and feature-freeze gates have not been completed. Additional UI and artwork fixes require rebuilding and device revalidation. No new Game Pack functionality is accepted yet.
