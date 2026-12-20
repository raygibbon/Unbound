# Unbound 2.0 refactor progress

Last updated: 2026-12-20. This is an incomplete implementation; do not treat the existing milestone documents as proof that the new assignment is complete.

## Starting point and working-tree safety

- Branch: `feature/unbound-2.0`, created from `origin/feature/android-platform` at `7f0b6f14fac242af73fde872923ddec1b5bf9c4a` after fetching origin.
- The two previously uncommitted changes to `LauncherActivity.java` and `ContentCatalogReconnectTest.java` were committed between sessions as `95e77ec967643f6a0b060bb3d539e77d963fdc8f`; their contents remain present. Baseline tests ran with these changes present.
- Other fetched branches: `origin/main` and `origin/docs/beta-design`; local `main` and `backup/pre-android-platform`. The beta-design branch contains additional design documents; it is not the implementation base.

## Milestones and tasks

- **U01 — in progress:** inspect all branches and code, inventory duplicate/dead code, configuration and content systems, naming, tracked generated files, UI, performance and tests; establish clean reproducible host and Android baselines. Branch created; production persistence, UI, launch and upstream-change inventory is in `docs/UNBOUND_2_AUDIT.md`. Per user direction, further broad audit is stopped and clean baseline validation is tracked separately from implementation.
- **U02 — in progress:** remove verified generated files and ignore them (six Python bytecode files removed from index); investigate and consolidate obsolete code, branding and documentation; write accurate README (initial replacement written; upstream README preserved); preserve license, application identity and data.
- **U03 — in progress:** `LibraryRepository` combines existing private and document inventory, classification, filtering and deduplication for the launcher; common pack record operations are in `GamePackStore`, controller profile resolution/copying is in `ControllerConfigStore`, and launcher jobs use a bounded executor; duplicate/import/metadata operations, a complete settings hierarchy and launch/session boundaries remain. define lifecycle, UI, library, packs, configuration, storage, input, engine and diagnostics boundaries; isolate upstream changes; split oversized components and consolidate execution paths.
- **U04 — in progress:** the launcher now obtains games and mods from `LibraryRepository`; durable storage and migration are not yet consolidated. consolidate catalogue and pack management; discovery, search/tags, artwork, favourites, recent games, dependency resolution, deterministic ordering, safe import/removal, duplicates, isolation and migration.
- **U05 — in progress:** touch profiles now persist an explicit vertical-aim switch, enabled by default for compatibility; the rest of the settings hierarchy remains outstanding. implement and validate defaults/global/game/session hierarchy and gameplay, graphics, touch, controller, audio and advanced settings; ensure persistence and engine ownership.
- **U06 — not started:** reusable theme and responsive controller-accessible home, library, detail, pack editor, content manager, settings, controller, touch editor and diagnostics screens; validate replacement paths.
- **U07 — in progress:** touch swipe and dual-stick pitch honor the vertical-aim switch; device validation remains. unified in-game overlay, quick settings and lifecycle actions; configurable touch and controller input, ownership and classic aiming.
- **U08 — in progress:** `EngineArguments` owns argument assembly, `EnginePreparation` handles private content, profile paths and resource staging, `EngineResources` verifies resources, and startup errors are returned to the launcher; consolidate engine bridge, launch specification, configuration/input translation, resources, saves, failure handling and session lifecycle.
- **U09 — not started:** measure and improve startup, scan, artwork, launch, storage, frame pacing, input, memory and repeated sessions; preserve private storage performance.
- **U10 — not started:** add required regression coverage, build ARM64 APK, run available emulator/device and legally available game compatibility tests; explicitly record untested cases.
- **U11 — not started:** final audit, obsolete path/resource cleanup, licensing, documentation, all tests, release build, commit and push.

## Baseline evidence and findings

- `sh tools/riftdeck/test-host.sh`: passed on 2026-12-20 with the two pre-existing changes present. Full local log: `build/unbound-2-host-baseline.log` (ignored build output).
- Clean ARM64 baseline build at `95e77ec96` completed in an isolated worktree and dependency directory. APK verification passed (SHA-256 `70a6a9b263934afbef7a62f1dcf2cfb3abbaefa755a7d2015583cd3be3a6f838`); no device execution was performed.
- Isolated original baseline host suite: `PYTHONDONTWRITEBYTECODE=1 sh tools/riftdeck/test-host.sh` passed in detached worktree at `95e77ec96`; log `build/unbound-clean-host.log`.
- Initial Android build without environment variables failed because `ANDROID_NDK_HOME` was not set; NDK 27.0.12077973 is installed under `~/Android/Sdk/ndk`. Retry with `ANDROID_HOME`, `ANDROID_SDK_ROOT` and `ANDROID_NDK_HOME` set completed successfully (`build/unbound-2-android-baseline.log`, final APK stage status 0). `sh tools/riftdeck/verify-android.sh` passed signature, ARM64 ELF, direct dependencies, JNI/SDL exports, resources and source marker; SHA-256 `a7000b86e66e772b9f38d568563049625249ceffa6107321427929b5037c9ab8`. Dynamic loading and device execution were not tested.
- `adb devices -l` showed one unauthorized USB device. No connected instrumentation, physical-device or game-compatibility tests have been performed in this session.
- Initial inventory: `LauncherActivity.java` is 2,122 lines and `ContentCatalog.java` 773 lines; `ManagedGames`, `ContentCatalog`, and `GamePackLibrary` coexist. The launcher merges `ManagedGames` private-file listings and `ContentCatalog` SQLite document references, while `GamePackLibrary` reads records from launcher preferences. Their identities and migration dependencies need detailed investigation before consolidation. `GameActivity` assembles renderer and profile arguments around `NativeLaunch`, while launcher settings are spread across launcher and controller preferences. Six tracked Python bytecode files were found. Existing app ID `org.riftdeck.app` must remain stable for data compatibility.
- Audit inventory `docs/UNBOUND_2_AUDIT.md` records branch differences, persisted identities, paths, UI responsibilities, engine integration, test gaps and migration hazards. Provider-backed opens are exercised by performance instrumentation tests and cannot be removed as dead code without replacing that test path.
- Engine integration extraction: host resource test and full host suite passed; integrated ARM64 debug build, APK verification and Android test APK compilation passed (APK SHA-256 `5ea04d0bc87ccb046d71d070a684ccf18b9d01e5ff79054daedaae0cbb898289`). `EnginePreparation` is integrated but provider handling, repeated launches, startup errors and activity lifecycle still require runtime validation.
- Controller configuration/executor extraction: controller precedence and engine-lock host checks passed; production and instrumentation Java compilation passed. The executor cancels queued/running tasks on activity destruction, while existing content cancellation signals remain. Full lifecycle and cancellation behavior is not yet validated.
- Pack store extraction: `GamePackLibraryTest` passed; an Android preference round-trip test was added and `assembleDebugAndroidTest` passed, but the new instrumentation test has not run. Existing preference keys, pack UUIDs, ordered mods and retained save directories are unchanged. Pack duplication/import and other metadata writes are still in the activity.
- Library repository extraction: `LibrarySelectionTest` passed (including local-versus-preserved identity deduplication); `build-android-apk.sh` compiled and packaged the production Java against the existing engine. Existing IDs, classification-before-deduplication, source ordering and retained pack references are preserved. Android instrumentation and end-to-end migration remain untested.
- `EngineArguments` extraction: host suite passed with complete content, renderer, touch and profile argument ordering and null-option cases. ARM64 debug build and APK verification passed; APK SHA-256 `261f48f2d2642858699a494d7ba65829ef7afb7f7eb3069ab2bb72940d1712b9`. This is a partial boundary, not a complete engine bridge.
- `ContentCatalog` has schema upgrades with a pre-migration backup, folder and individual URI records, canonical identities, aliases, exclusions and fingerprint caching. Preserve these and existing preference-backed pack IDs when consolidating; existing migration instrumentation tests require an authorized Android device.
- Against initial commit `255e14149`, 36 files under `src` differ (including the added `src/riftdeck` components and edits in engine lifecycle, input, GLES and rendering); each modification still requires upstream review before declaring it minimal.
- Vertical touch aim: host suite passed with zero and bounded native vertical scale and zero-value Java argument tests. The setting defaults to enabled for existing profiles; physical controller axes are not modified. ARM64 debug build and APK verification passed (SHA-256 `16d5cfe9d1ff5b34c534032a1cdd464791a158163e48855c081adabcc2b83f4e`); on-device interaction validation remains.
- An APK release build is not yet established; existing Cart documentation says the adapter currently supports debug builds only.

## Outstanding defects and blockers

- The requested end-to-end redesign and validation remain incomplete; no compatibility claim is made.
- Device authorization is required for connected tests. Game files and suitable test devices have not been established.
- Preserve the existing data and the changes in commit `95e77ec96` during migration.

## Exact next action

Continue moving pack duplication/import and configuration writes into their stores, strengthen background cancellation and session lifecycle, then implement the remaining catalogue and frontend requirements. Validate startup and repeated launches when runtime testing is available. Continue U02–U11 and record tests and commits as work proceeds.
