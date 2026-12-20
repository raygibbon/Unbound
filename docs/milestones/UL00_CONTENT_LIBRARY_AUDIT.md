# Unbound content library and identity audit

Status: audit only; the reference-based library, cross-application migration and
native SAF integration are **not implemented**. The existing importer remains
in use. Do not interpret the Unbound launcher label as completion of the rename.

## Current data flow

* `LauncherActivity` uses `ACTION_OPEN_DOCUMENT_TREE`, saves one persisted game
  tree URI and enumerates only its immediate children. Rescan invokes the same
  importer. Individual game and mod selections use `ACTION_OPEN_DOCUMENT`;
  their document permissions are not persisted because the bytes are copied.
* `ManagedGames.importFile` streams each selected file to a temporary private
  file, calculates SHA-256 during the copy, validates it, hashes the temporary
  file again and moves it into `files/iwads/<sha256>/<filename>` or
  `files/mods/<sha256>/<filename>`. Existing targets are hashed again. Its
  4 GiB size limit prevents some large packages. `WadInfo` opens WADs with
  `RandomAccessFile` and ZIP packages with `ZipFile`; it traverses WAD directory
  entries or ZIP metadata, not entire extracted archives. It treats some PWADs
  as requiring a base and currently limits package entries and sizes.
* The launcher reconstructs the catalogue from those private directories.
  Game and mod identities, preferences, pack manifests, artwork overrides and
  profile directory names depend on SHA-256 and filenames. `LibrarySelection`
  reconciles against the currently available list. `ModSelection` stores an
  ordered list of mod identities, separately for each game and pack; the UI
  changes order through selection order. Missing selected mods stop launch.
* Before every launch, the launcher hashes the entire game and each selected
  mod again, then sends private absolute paths through `GameActivity` and
  `NativeLaunch` into tokenised UZDoom arguments. Engine assets are separately
  hashed and staged in private storage; config and save files are private by
  design. Artwork overrides are also copied into private storage, which is
  allowed for artwork but must be included in migration.
* UZDoom's `src/common/filesystem/source/files.cpp` opens file names via
  `myfopen` and `FileReader::OpenFile`. `resourcefile.cpp` can reopen archive
  paths for independent readers. A URI cannot simply be passed as a filename:
  both initial opens and reopens, path existence/identification and the
  separate `:engine` process must be handled. Passing a descriptor across the
  activity boundary requires explicit ownership and seekability checks; merely
  duplicating a descriptor does not create independent file offsets. Provider
  grants, archive reopens and lifetime through engine shutdown need device
  testing. Desktop file behavior must stay unchanged.
* UZDoom includes a 7z reader in `file_7z.cpp`; its entry reader explicitly
  returns a memory buffer and uses a mutex for archive access. Engine presence
  alone does not establish bounded-memory PK7 support for large entries, so PK7
  needs separate measurement and explicit policy before being advertised.

## Migration and implementation gates

1. `org.riftdeck.app` and `org.unbound.app` have separate Android sandboxes and
   URI grants. The old application must export user data through a user-chosen
   document and the new application must import it; neither can assume access
   to the other's private files. The current pack manifest is not a complete
   migration archive. Export/import must cover content or reassociation,
   assignments, pack identities, saves, configs, preferences, touch/controller
   settings, artwork, metadata and folder references. Grants must be requested
   again. Verify before any optional, explicitly requested cleanup; never delete
   original content automatically.
2. Create a persistent catalogue with stable identities independent of file
   hashes and filenames, explicit category, URI, metadata and unavailable
   states. Reconciliation must retain assignments when a provider disappears.
   Scan recursively in the background, persist grants, support cancellation and
   incremental metadata updates, and surface revoked or non-seekable access.
3. Implement and test a reusable native access boundary for initial opens and
   independent archive reopens, including descriptor ownership, concurrent
   random access and engine process lifetime. Avoid full-file caching and
   implicit copy fallback. Validate actual WAD and PK3 engine loading before
   claiming zero-copy integration.
4. Preserve ordered per-pack references and profiles while mapping old hashes
   to new stable IDs. Verify replacement bytes explicitly before offering to
   reclaim an old private copy, and make each migration step resumable.
5. Rename package, JNI symbols, build tooling and active branding together,
   and provide migration before treating the application-ID change as ready.
   The GitHub repository rename remains a separate remote operation requiring
   explicit authorization.

## Acceptance evidence still required

Fresh Android and desktop builds, host and native tests, device and reboot SAF
lifecycle checks, real engine WAD/PK3 launches, migration round trips, controller
and touch checks, file descriptor leak checks, and measured storage, scanning,
memory and gameplay performance remain outstanding. The existing importer does
not satisfy the zero-copy acceptance criteria. No physical-device validation is
claimed by this audit.
