# Android Build Performance and CART Native Optimisation

Status: in progress. Do not mark accepted until the standard CART command uses
the verified optimized engine profile, incremental builds are measured, and the
gameplay workloads pass on device.

This campaign spans Unbound and CART. Keep inventory, launcher, controller, and
gameplay behavior out of scope. Existing local changes in both repositories are
preserved.

## Milestones

| ID | Scope | Status |
| --- | --- | --- |
| B00 | Preserve optimized native performance independently of APK Debug mode; verify compiler commands, packaged identity, and installed binary. | Profile identity and data-preserving device smoke test verified; gameplay benchmark pending |
| B01 | Profile clean and unchanged full build pipelines and record per-stage timings. | Incremental timings measured; clean-from-empty baseline pending |
| B02 | Incrementally stage only native engine inputs; retain integrity and patch tests. | Implemented; full Android engine/APK build and host tests pass |
| B03 | Fingerprint dependency inputs and validate cached outputs, including deep verification. | Implemented for host generators, Android libraries, and codec build/install outputs; final warm-hit check after stable CMake fingerprint normalization pending |
| B04 | Use incremental CMake/Ninja builds, safe parallelism, and profile-specific caches. | Implemented and exercised with Ninja, ccache, memory-aware jobs, and profile-separated engine directories |
| B05 | Make generated Java, assets, JNI libraries, stripping, and Gradle packaging dependency-aware. | Incremental source/library/resource staging implemented; unchanged Gradle package verified |
| B06 | Extend CART's generic external-CMake orchestration and preserve SDL3 projects. | Not started |
| B07 | Detect and repair relocated caches and symlinks; report/prune cache safely. | Relocation retry, libvpx dependency repair, locked inspection, dry-run and bounded explicit pruning implemented; host tests pass |
| B08 | Report decisions, rebuild reasons, identities, errors, and stage timings. | Stage timings and selected cache hit/miss reasons implemented; full diagnostics pending |
| B09 | Verify equivalent gameplay performance for default and explicit RelWithDebInfo. | Not tested; launcher smoke test only |
| B10 | Add the full build-isolation, cache, corruption, relocation, lock, and CART compatibility matrix. | Host regression suite passes; full acceptance matrix pending |
| B11 | Measure before/after time, cache-hit rate, and disk usage against acceptance goals. | Warm incremental timings recorded; clean-build comparison and acceptance thresholds pending |

## Verification update (2026-12-03)

- The complete default `tools/riftdeck/build-android.sh` pipeline passed with
  Ninja, ccache and memory-aware parallelism: dependencies/engine/APK stages
  reported **6/64/2 s**, **72.46 s** total. The second explicit
  `RIFTDECK_NATIVE_PROFILE=RelWithDebInfo` run reported **4/5/1 s**,
  **10.01 s** total, with Ninja reporting no engine work. Both resolve to
  `RelWithDebInfo`, `-O2 -g -DNDEBUG`; engine SHA-256 was
  `b5b006fe68f82e744cb6e4ec6908b0ef868a73f9ac0bffa434cfbef8f487cb78`
  and APK SHA-256 was
  `d96f427dfc63824831b46f637c09e06275d25c0ec8c25682c2b9a3c5a4edd47e`.
- APK signature, ARM64 ELF dependencies, required exports/resources, and
  staged-engine source marker passed `verify-android-apk.py`. The installed
  package was inspected read-only: its packaged `libmain.so` SHA-256,
  `8ef0198b5a5d0cca94a92b05a88b4480bef8166673d4a0dc82d46d1d72380598`,
  matches the current candidate. The installed and candidate APK signing
  certificate SHA-256 is
  `12064a4600f435a7421e6381a7748b95bcb9ead2bb5f07b352b1a1ebc24822a8`.
  No install or app-data operation was needed.
- `sh tools/riftdeck/test-host.sh` passed. The full build log shows unchanged
  snapshots for the pinned dependencies, a libvpx output-cache hit, and
  no-work Ninja builds for mpg123 and other dependencies on the explicit-profile
  repeat. `du -sb build/riftdeck-deps` measured **8,083,397,127 bytes**. The
  locked pruning dry run identified **6,308,018,745 bytes** in retired
  generated snapshots; no cache entries were deleted. A clean-from-empty
  baseline remains unmeasured.
- A controlled removable-card/provider versus private-file pair completed with
  identical WAD/PK3 hashes, empty configuration, GLES2, 800x1340 display, and
  MAP01. Both 56-second native captures were complete, ordered, and
  stop-acknowledged. The matched first 25 seconds after observed level entry
  averaged **88.34 FPS (provider)** and **88.11 FPS (private)**; slowest-1%
  rates were **23.83** and **23.98 FPS**, respectively. Provider/private
  p99 frame times were **19.63/24.13 ms**. Thus private files did not remove
  gameplay frame stalls or improve the measured in-level frame rates.
- Native cumulative I/O showed provider versus private read time of
  **1.52/0.061 s for the WAD** and **6.20/0.370 s for the PK3**. Engine-start
  to level-entry time was **19.33 s** provider and **9.19 s** private. This
  supports a removable-storage launch/read-latency cost, but does not show
  that provider I/O causes the in-game frame-time stalls. Do not add a
  persistent content cache based on this pair. Perfetto recorded 229 Binder
  transactions in each direction between the engine and the external-storage
  process in A, with 62 game-attributed provider Binder-thread wakeups; B had
  no such transactions. Most provider-thread wakeups in A came from unrelated
  system/media processes. Trace Processor results and limitations are recorded
  in `ANDROID_RUNTIME_PERFORMANCE.md`; FUSE wait time remains unmeasured.
- B07 now has locked, read-only cache inspection and dry-run pruning of only
  recognized `.previous-*` generated snapshots; deletion requires explicit
  `--prune --apply`. The focused host test covers stale/current entries,
  symlinks, outside-root sentinels, and an active build lock.
  Run `python3 tools/riftdeck/cache-maintenance.py --prune` to inspect candidates;
  pass `--apply` only when their removal is intended.

## Follow-up verification (2026-12-03)

- At Unbound revision `8daf31709`, the default CART debug build completed and
  passed APK verification in 67.7 s wall time. Dependencies, engine and APK
  reported 7/52/8 s; the engine linked `src/libmain.so`. This was an existing
  cache, not a clean build. A subsequent explicit `RelWithDebInfo` build
  completed in 6.8 s, with stages at 3/2/1 s and no engine work; Gradle reported
  34/34 tasks up to date. These runs are not a clean before/after comparison.
- The effective engine CMake settings remained `RelWithDebInfo`,
  `-O2 -g -DNDEBUG`, Ninja and `/usr/bin/ccache`. The engine library SHA-256
  was `3d181fbe006f75365bb765c99bd36bc2ffe7f92503a7748e2212d3df9e8fbeae`;
  the APK SHA-256 for both runs was
  `6d8b338e748a9c6b7215d4dcc1f2a1a508f3ed45c9098e0e10025b990280d9b9`.
  A read-only pull of the installed APK showed its packaged `libmain.so`
  SHA-256 matched the candidate:
  `c8247dee836858b76a9504a9a604079bbdeb61ed644a2d17aae337aaab7dc363`.
  No deployment or gameplay test was performed in this follow-up.
- The corrected mpg123 header retained its mtime across the two builds, and
  Ninja reported no work for mpg123 in each. The conditional copy was already
  present in `8daf31709`.
- The SDL include link is now repaired to a relative target when stale or
  absolute. A real file or directory at that path is preserved and reported as
  an error. The relocation and preservation regression and the host suite pass.
- B03's output validation is implemented, with the final normalized warm-hit
  run pending; B06–B11 and gameplay acceptance remain open. This follow-up does
  not establish clean-build performance or gameplay equivalence.

## B03 dependency-output verification (2026-12-03)

- Added source/configuration/toolchain fingerprints and SHA-256 output stamps
  for the host `re2c`, `lemon`, and `zipdir` tools (including `lempar.c`),
  SDL2, OpenAL, mpg123, FluidLite, and Ogg/Vorbis/FLAC/Opus/libsndfile build
  and install outputs. Codec fingerprints include their relevant installed
  upstream archives and headers. Output validators use `llvm-ar`, Android
  `llvm-readelf`, or executable checks as appropriate. A changed input,
  missing stamp, or modified output removes the affected artifact before its
  native build; successful outputs are re-recorded afterward.
- Focused host tests cover stable fingerprints, transitive-input/configuration
  invalidation, archive/ELF/executable validation, and corruption-triggered
  rebuilds. The full host regression suite passed after host-output caching was
  added; focused B03 tests also passed after the subsequent fingerprint fix.
- The default and explicit `RelWithDebInfo` full pipelines both completed
  during this work. The native engine SHA-256 remained
  `b5b006fe68f82e744cb6e4ec6908b0ef868a73f9ac0bffa434cfbef8f487cb78`; both
  APKs were `bfe26ebe60705197ec3619c875e9021adaa54bf884804a06f4aca07e9125e81a`.
  The effective engine settings were `RelWithDebInfo`, `-O2 -g -DNDEBUG`,
  Ninja, and ccache. The default pipeline reported dependencies/engine/APK at
  **6/2/1 s**. The first explicit-profile run after adding host stamps reported
  **6/60/1 s** because host outputs were conservatively rebuilt.
- Diagnosis found the root CMake cache's `SDL2_LIBRARY_TEMP` scratch list grows
  on each configure and is unrelated to host-generator build inputs. The
  fingerprint helper now excludes only that transient CMake-cache entry, with
  a regression assertion that scratch-list changes do not invalidate outputs.
  The final warm-hit run after this normalization was blocked because another
  Android build held the shared build lock; the lock was left intact. B03's
  final warm-cache acceptance remains pending that safe rerun.

## Current verification (2026-12-02)

- Tested Unbound source revision: `2d658e141c4d6c896405276c8ca759b28e7bfc3d`
  on `feature/android-platform`, with the working-tree changes described in
  this campaign. CART source revision: `31a11a457f06ad2af1226f9a0054fb1797c53fee`
  on `feature/sdl2-cmake-backend`. Existing CART source changes were not edited;
  its generated `build/linux` outputs were refreshed by running CART.
- The standard `tools/riftdeck/cart android build debug` and APK verifier both
  passed with the default profile and with
  `RIFTDECK_NATIVE_PROFILE=RelWithDebInfo`. Both used Ninja and
  `RelWithDebInfo`, `-O2 -g -DNDEBUG`, and `/usr/bin/ccache`.
- The unstripped engine `libmain.so` SHA-256 was identical in both workflows:
  `3d181fbe006f75365bb765c99bd36bc2ffe7f92503a7748e2212d3df9e8fbeae`.
  The packaged `libmain.so` SHA-256 was identical:
  `c8247dee836858b76a9504a9a604079bbdeb61ed644a2d17aae337aaab7dc363`.
  The current APK SHA-256 is
  `c74bd591c42e90e8c0014de0bdcd7432898084dbfc984449052a2fd448accd2f`.
  Its signing certificate SHA-256 is
  `12064a4600f435a7421e6381a7748b95bcb9ead2bb5f07b352b1a1ebc24822a8`.
- After the warmed caches were stable, the default CART run reported
  dependencies/engine/APK as **3/2/2 s**; explicit `RelWithDebInfo` reported
  **3/2/1 s**. Total wall time for the two consecutive runs was **15 s**.
  Ninja reported no engine work; direct unchanged engine builds measured
  **4 s** including configure/staging, with `ninja: no work to do`.
- At this historical verification point, dependency staging recorded
  SHA-256 integrity manifests for extracted source trees, and libvpx had
  output checksum/`llvm-ar` validation. The later B03 update above adds
  fingerprinted output validation for the remaining host and Android
  dependencies.
- APK packaging now preserves mtimes/content for unchanged resources and
  native libraries, validates stripped `libmain.so` staging, and stages the
  patched SDL Java tree incrementally. A second unchanged APK packaging run
  completed in **1 s**; Gradle reported **34/34 tasks up-to-date**. The host
  suite includes corruption/recovery tests for the new dependency and APK
  staging helpers.
- `sh tools/riftdeck/test-host.sh` passed after these changes. The device had
  the same package name, version code/name, and signing certificate as the
  candidate APK. Before deployment, the 21 MiB app-private data tree was
  backed up to `/tmp/unbound-appdata-before-build-upgrade.tar.gz`
  (SHA-256 `1b96bbfd9c51e1abc3e22575d0f102bd5a2f819e68030613ddf84dc009045bb3`).
  The candidate was installed with `adb install -r`; no uninstall or app-data
  clear occurred. `LauncherActivity` started successfully in 2.0 s, and the
  existing `doom`, `games`, and `profiles` directories remained present.
- No gameplay workload was launched or benchmarked. Project Brutality
  performance equivalence, a clean-from-empty full build, the complete B00–B11
  acceptance matrix, CART's generic external-CMake integration, and safe cache
  inspection/pruning remain open. The recorded ccache aggregate was 25 hits
  out of 1,698 cacheable calls (1.47%); this is not yet a clean-build cache
  effectiveness measurement.

## Original baseline record (historical)

- Unbound branch/revision: `feature/android-platform`,
  `c1828727dd6353bf91d2322a7a4df748787f3320`.
- CART branch/revision: `feature/sdl2-cmake-backend`,
  `31a11a457f06ad2af1226f9a0054fb1797c53fee`.
- Both trees contain pre-existing uncommitted changes. CART's Java-source
  configuration/export edits and generated build outputs were inspected and
  left untouched.
- `sh tools/riftdeck/build-android-apk.sh` unchanged-package baseline:
  **1.38 s real**. Gradle was entirely up to date, but the script still recopied
  Java/resources and ran the SDL patch step.
- `sh tools/riftdeck/build-android.sh` baseline: **0.35 s real, failed** while
  configuring `codec-ogg`; CMake reported that the cache had been created under
  the old `/home/rgibbon/Sync/git/RiftDeck` checkout. A retry progressed through
  `codec-ogg` but failed at `codec-vorbis` with the same relocation issue
  (**0.60 s real**). No clean build has been measured.
- Existing Android dependency/build cache: **5.4 GiB**. Four retained engine
  build directories are each about **991 MiB**; the three `.previous-*`
  directories account for about 3 GiB. Free filesystem space at measurement:
  **67 GiB**.
- Engine cache uses Unix Makefiles, not Ninja. Its `CMAKE_CACHEFILE_DIR` and
  `CMAKE_HOME_DIRECTORY` still point under the removed RiftDeck path. The
  generated `include/SDL2` symlink is relative and resolves inside the current
  checkout.
- Existing engine cache is `RelWithDebInfo`; the actual `zdoom` C/C++ compile
  commands contain `-O2 -g -DNDEBUG` (plus project/toolchain flags). The
  unstripped engine `.so` retains `.debug_info`, `.debug_line`, and `.symtab`;
  APK staging strips debug sections.
- `native-profile.sh` defaults to `RelWithDebInfo` and `-O2 -g -DNDEBUG`.
  Unsetting `RIFTDECK_NATIVE_PROFILE` and explicitly setting it to
  `RelWithDebInfo` resolve to the same values. A regression assertion now
  covers this. The currently inspected source does not explain why the user's
  earlier explicit environment invocation improved performance; verify actual
  installed binary identity and reproduce both workflows before drawing that
  conclusion.
- The relocated CMake-cache retry now advances past the old cache-path errors.
  Stale libvpx dependency-file paths were repaired; the dependency build
  completed in **7.32 s** and corrected 1,369 generated dependency paths.
- An engine build exposed a distinct stale `CMAKE_HOME_DIRECTORY` after
  checkout relocation. The configure helper now preserves that incompatible
  build tree as `*.previous-relocated-N` and configures a fresh tree rather
  than repeatedly retrying or overwriting the old cache.
- The first fresh engine attempt revealed that root `CONTRIBUTORS` is copied
  into the game resources; it is now included in the native staging inputs.
  The restarted build was paused before completion to address the SAF folder
  reconnect report. A successful full engine/APK build remains unverified.
- A second dependency build completed in **7.37 s** with all dependency input
  snapshots unchanged, but still recompiled `libmpg123` objects. Dependency
  output validation and no-op build behavior remain B03 work.
- B02 now fingerprints only engine source/configuration inputs and Android
  patch contents, excluding launcher Java, application artwork, and unrelated
  documentation. It keeps `CONTRIBUTORS` because CMake copies it into the
  packaged game resources. Patches are applied to a temporary source view;
  only changed files are synchronized into the stable `engine-stage`, stage
  tampering is repaired, and engine identity derives from the patched output
  tree. The prior `.previous-*` build trees are no longer rotated by staging.
- B02 host regression coverage passes for unrelated-file changes, source
  additions/removals, patch edits/removals, patch-metadata-only edits,
  tampering, and build-cache retention. On the existing checkout the first
  filtered stage completed in **8.02 s**; the unchanged stage completed in
  **0.95 s** with the engine `CMakeCache.txt`, staged source metadata, and
  output fingerprint unchanged. After the CMake-required `CONTRIBUTORS` input
  was included, the current staged output identity is `e91932ae26a3`.
- `sh tools/riftdeck/test-host.sh` passed after the CMake/libvpx relocation
  fixes and incremental staging changes.

## Acceptance evidence still required

Measure clean and unchanged end-to-end builds after making relocation safe.
Record per-stage timings and cache hit/miss reasons. Verify default and explicit
profile compile commands, output identities and installed libraries; benchmark
Vanilla Doom II, Brutal Doom, Project Brutality, and Horde Level 3 under matching
settings if device access permits. Exercise all B10 regression cases and verify
that Java, artwork, and documentation-only changes do not rebuild native code.
Document exact revisions, APK hashes, disk usage, and unresolved failures.
