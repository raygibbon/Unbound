# S01: Local storage management

Status: **implemented and device-tested**, with the limitations below.

The launcher can use a verified private copy even when its original document
is unavailable. Catalogue references and profile identities remain unchanged.
Cache lookup groups content by SHA-256 and reuses a verified copy for different
source names. When multiple verified files already exist for an identity, the
launcher removes redundant private copies while it holds `EngineLock`.

Settings now contains Storage management: capacity, free space, private
resource usage, game/mod names and sizes, per-resource removal, unused-copy
removal and confirmed clear-all. Removal is restricted to the private
`launch-content/content/<SHA-256>` tree and requires `EngineLock`; library
entries, originals, profiles and saves are not removal targets. Incomplete
`.part` files are ignored as launch candidates, so a later launch can retry;
they remain visible as local storage for explicit removal.

Android's app sandbox denied hard-link creation on the test device, so the
implementation reuses an existing ordinary file instead. Cache files are still
hashed before use: no sufficiently strong, portable integrity attestation was
established to safely skip that verification. This retains the baseline's
full-file verification cost rather than substituting a metadata-only guess.

## Evidence

* Backed up `files`, `shared_prefs` and `databases` before migration to
  `/tmp/unbound-s01-before-migration.tar`, SHA-256
  `0116a684f9871729c82944eb456ab3f15bcf56a1a1d4115690e1f9d32528c763`.
* Host regression suite and Android `PrivateContentTest` passed. The latter
  covers copy verification, unavailable source, corruption, same-hash names,
  duplicate cleanup, traversal rejection and engine-lock exclusion in an
  isolated test directory.
* A normal launcher start on the candidate used the same direct private WAD
  and PK3 paths; a live file-descriptor snapshot showed those private files.
  The storage screen was inspected on the Redmi Pad without deleting user
  copies. The user confirmed that DF01 and DF03 remained smooth compared with
  S00; this is subjective gameplay feedback rather than a new timing capture.
* Build remains Android debug with the baseline native `RelWithDebInfo`
  artifacts; APK upgrades used `adb install -r`.
* Expanded isolated Android tests passed for low-space preflight, a truncated
  source, recovery beside a stale partial file, and selection of a verified
  local game whose original catalogue reference is unavailable. The same
  `forLaunch` method used by the launcher succeeded without consulting a
  deliberately failing source and rejected a corrupt copy when offline.

## Remaining

An actual provider outage through the complete normal launcher was not
reproduced; offline selection and launch-path decisions were tested with
isolated fixtures instead. Removal was tested in an isolated private tree,
not against the user's copies. The user gameplay comparison is qualitative.
Full-file hashing remains in use because a safe shortcut was not established.
