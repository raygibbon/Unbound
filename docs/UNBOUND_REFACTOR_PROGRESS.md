# Unbound 2.0 refactor progress

Last updated: 2026-12-20. This is an incomplete implementation; do not treat the existing milestone documents as proof that the new assignment is complete.

## Starting point and working-tree safety

- Branch: `feature/unbound-2.0`, created from `origin/feature/android-platform` at `7f0b6f14fac242af73fde872923ddec1b5bf9c4a` after fetching origin.
- Pre-existing uncommitted changes: `android/app/src/main/java/org/riftdeck/app/LauncherActivity.java` and `android/app/src/androidTest/java/org/riftdeck/app/ContentCatalogReconnectTest.java`. Preserve them; they were present before this work and are not included in the cleanup commit. Baseline tests below ran with these changes present.
- Other fetched branches: `origin/main` and `origin/docs/beta-design`; local `main` and `backup/pre-android-platform`. The beta-design branch contains additional design documents; it is not the implementation base.

## Milestones and tasks

- **U01 — in progress:** inspect all branches and code, inventory duplicate/dead code, configuration and content systems, naming, tracked generated files, UI, performance and tests; establish clean reproducible host and Android baselines. Branch created and initial inventory begun; full audit remains.
- **U02 — in progress:** remove verified generated files and ignore them (six Python bytecode files removed from index); investigate and consolidate obsolete code, branding and documentation; write accurate README; preserve license, application identity and data.
- **U03 — not started:** define lifecycle, UI, library, packs, configuration, storage, input, engine and diagnostics boundaries; isolate upstream changes; split oversized components and consolidate execution paths.
- **U04 — not started:** consolidate catalogue and pack management; discovery, search/tags, artwork, favourites, recent games, dependency resolution, deterministic ordering, safe import/removal, duplicates, isolation and migration.
- **U05 — not started:** implement and validate defaults/global/game/session hierarchy and gameplay, graphics, touch, controller, audio and advanced settings; ensure persistence and engine ownership.
- **U06 — not started:** reusable theme and responsive controller-accessible home, library, detail, pack editor, content manager, settings, controller, touch editor and diagnostics screens; validate replacement paths.
- **U07 — not started:** unified in-game overlay, quick settings and lifecycle actions; configurable touch and controller input, ownership and classic aiming.
- **U08 — not started:** consolidate engine bridge, launch specification, configuration/input translation, resources, saves, failure handling and session lifecycle.
- **U09 — not started:** measure and improve startup, scan, artwork, launch, storage, frame pacing, input, memory and repeated sessions; preserve private storage performance.
- **U10 — not started:** add required regression coverage, build ARM64 APK, run available emulator/device and legally available game compatibility tests; explicitly record untested cases.
- **U11 — not started:** final audit, obsolete path/resource cleanup, licensing, documentation, all tests, release build, commit and push.

## Baseline evidence and findings

- `sh tools/riftdeck/test-host.sh`: passed on 2026-12-20 with the two pre-existing changes present. Full local log: `build/unbound-2-host-baseline.log` (ignored build output).
- Initial Android build without environment variables failed because `ANDROID_NDK_HOME` was not set; NDK 27.0.12077973 is installed under `~/Android/Sdk/ndk`. Retry with `ANDROID_HOME`, `ANDROID_SDK_ROOT` and `ANDROID_NDK_HOME` set is underway; inspect `build/unbound-2-android-baseline.log` for result. A prior output artifact is not evidence of this build passing.
- `adb devices -l` showed one unauthorized USB device. No connected instrumentation, physical-device or game-compatibility tests have been performed in this session.
- Initial inventory: `LauncherActivity.java` is 2,122 lines and `ContentCatalog.java` 773 lines; `ManagedGames`, `ContentCatalog`, and `GamePackLibrary` coexist. Their responsibilities and migration dependencies still need detailed investigation before consolidation. Six tracked Python bytecode files were found. Existing app ID `org.riftdeck.app` must remain stable for data compatibility.
- An APK release build is not yet established; existing Cart documentation says the adapter currently supports debug builds only.

## Outstanding defects and blockers

- The requested end-to-end redesign and validation remain incomplete; no compatibility claim is made.
- Device authorization is required for connected tests. Game files and suitable test devices have not been established.
- The two pre-existing edits must not be accidentally committed or discarded.

## Exact next action

Check the active Android build and record its exit status. If interrupted, rerun `ANDROID_HOME="$HOME/Android/Sdk" ANDROID_SDK_ROOT="$HOME/Android/Sdk" ANDROID_NDK_HOME="$HOME/Android/Sdk/ndk/27.0.12077973" sh tools/riftdeck/build-android.sh` and verify the resulting APK. Continue the U01 audit and work through the remaining milestones, updating this file and committing validated work without including the pre-existing edits.
