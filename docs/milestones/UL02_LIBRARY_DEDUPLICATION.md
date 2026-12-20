# Mandatory library deduplication and idempotent registration

Status: in progress; not accepted. The changes add streaming SHA-256 fingerprints
and a metadata-based cache, SAF reference revalidation, fingerprint-based
inventory deduplication, launch-time reference checks, inventory-management
actions, and a pre-migration catalogue backup. These changes are not yet proven
to satisfy the complete requirements below.

The schema retains the legacy document-derived catalogue ID and adds a separate
content fingerprint, so a hash does not replace the identity used by existing
preferences. Fingerprints are computed from bytes; filename and size alone are
not used as content identity. The current repair/reconciliation implementation
and migration behavior still need verification against a populated, upgraded
installation. In particular, relocation-aware preservation of all user
associations and safe conflict handling for profiles and saves are not accepted.

## Validation record

- Base source revision: `c1828727dd6353bf91d2322a7a4df748787f3320`; working-tree
  changes are uncommitted.
- `sh tools/riftdeck/test-host.sh`: passed, including content fingerprint and
  cancellation coverage.
- `sh tools/riftdeck/build-android-apk.sh`: passed.
- Debug APK SHA-256:
  `9c247e4b6f0f066b3491c929bbbd673178f016083e2582baf1e68b51911498d7`
- The first connected migration-test attempt exposed a backup failure:
  SQLite could not create the `ATTACH` destination file. The backup now creates
  the destination explicitly before attaching it and cleans up after closing the
  database handle.
- `connectedDebugAndroidTest`: passed 1 test on Android 16 device
  `24075RP89G` after the backup fix.
- A pre-upgrade v4 catalogue snapshot was saved at
  `/tmp/unbound-inventory-before-20261202/content-catalog.db`. SQLite integrity
  check passed; it contains 3 folders, 31 folder references, 3 individually
  registered references, and 32 canonical rows. Its SHA-256 is
  `1dc6aca0385faadacddd2606d067e1ce2955ca3e0d83d3f42f396dbf9df4bea4`.
- After installation was permitted, the saved v4 catalogue was restored and
  migrated by launching the app. The app remained running; the migrated
  catalogue passed SQLite integrity check at schema version 5 with 3 folders,
  31 folder references, 3 individual references, and 32 canonical rows. The
  pre-migration backup passed integrity check at version 4 with the same row
  counts. Their captured SHA-256 values were respectively
  `f31177a4074d8237d44e95f1c80254197659a2162f1a5a0787a26beedaa21f83` and
  `286c8935eee8b59a088d135cf450dc0bf129ab86a64210c4847fbad161c82089`.
- A force-stop/relaunch retained schema version 5, all catalogue row counts,
  and the backup. Because the earlier uninstall removed SAF grants, the app
  marked 2 of 3 folders and all 3 individually registered documents unavailable;
  those references remain in the catalogue and need user reconnection.
- Only the catalogue database was saved. The private app sandbox, including
  profiles, settings, and saves, was not backed up before the earlier device-test
  incident; the catalogue was restored, but recovery of those other files cannot
  be claimed.

## Outstanding acceptance work

Still required: repeated file/folder registration, overlapping folders,
same-name/different-bytes and same-bytes/different-names cases, relocation and
renaming for games and mods, deleted and revoked SAF references, cancellation and
failure behavior, managed-file reconciliation, duplicate legacy records,
restart persistence, assignment/pack/artwork/controller preservation, launch
with ordered mods, and repair of the current inventory without clearing app data.
Also required: conflict-safe profile/save handling, progress and cancellation
coverage for full scans, full host tests, APK verification, and real-device
testing. No original user files may be deleted during reconciliation. Keep this
milestone open until these cases pass.

## Follow-up: unavailable legacy references in the playable library

The connected device catalogue contained legacy rows with no SHA-256 fingerprint
and references in folders whose SAF grants were unavailable. The launcher
included those rows in the playable list, where they could appear beside a
verified copy even though their bytes could not be compared. Game and mod
selection now excludes unavailable references; they remain visible and
recoverable in Inventory Management and are not deleted. The host regression
suite passed, the APK built and installed, and a live launcher hierarchy dump
showed one tile each for DOOM.WAD, DOOM2.WAD, freedoom2.wad, PLUTONIA.WAD,
SANDY.wad, and TNT.WAD. This addresses unavailable stale duplicates, not
deduplication of accessible legacy records whose fingerprints have not yet been
computed. Updated debug APK SHA-256:
`a43e62fed6b34c5722488a050e570fad99bd94906c9e5c0735e819e7da907fe0`.

## Follow-up: reconnecting revoked folder grants

The folder-management reconnect action previously treated a replacement
selection as a new folder. The stale URI remained registered, so every
"Rescan All" continued to hit the revoked grant and report it again. Reconnect
now carries the selected old folder through the picker, verifies the returned
persistent read grant, and replaces that folder registration transactionally.
Old document references are retained as unavailable until the new selection is
scanned; matching content identity and user associations are not discarded.
When adding a folder while unavailable folders of the same category exist, the
launcher asks whether to reconnect one or add a separate location. Scan errors
now include the URI of the folder that failed.

The Android migration and reconnect instrumentation tests passed on Android 16
device `24075RP89G` (`connectedDebugAndroidTest`, 2 tests). The final UI update
compiled successfully. A subsequent instrumentation rerun was canceled before
executing tests because Android returned `INSTALL_FAILED_USER_RESTRICTED`
("Install canceled by user"). After explicit user approval, `adb install -r`
successfully installed the updated debug APK without clearing app data. Its
SHA-256 is `05ea38dc705cd8c145340b54d29bb0ad0d928e3813899fc670f3714eaef075f3`.
Instrumentation was not rerun after installation. The full native engine build
was not completed in this follow-up.
