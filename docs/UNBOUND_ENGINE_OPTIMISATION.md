# Android engine optimisation programme

Baseline: `3c61ce75b` (merged main), branch `feature/android-engine-optimisation`. Preserve SDL2, Cart, UZDoom 5.0.3 compatibility and existing application data. Device results must not be inferred from build results.

| Milestone | Status |
| --- | --- |
| P00 Baseline and selection | In progress: baseline host suite passed; base and imported-pack selection fixes and restored-selection reconciliation have host-suite and Android Java compilation coverage; the UI and asynchronous refresh paths still require device testing. Device performance capture pending. |
| P01 GLES shader cache | In progress: GLES 3 core and GLES 2 OES binary caching is opt-in, uses a bounded asynchronous worker and access-order eviction, and rechecks capability and binary formats per context. Dedicated host tests cover deferred writes, LRU, reload, corruption and concurrency. Driver/device validation and cold/warm measurements remain open. |
| P02 GLES 3.x | In progress: GLES 3 extension enumeration is context-specific; the genuine GLES 3 renderer and fallback remain unimplemented. |
| P03 GPU batching | Not implemented. |
| P04 ARM64 ZScript | Not implemented. |
| P05 Driver overhead | Not implemented. |
| P06 Visibility culling | Not implemented. |
| P07 Mobile GPU | Not implemented. |
| P08 Synchronisation | Not implemented. |
| P09 Texture and memory | Not implemented. |
| P10 Audio | Not implemented. |
| P11 Upstream fixes | Not implemented. |

Existing measurement tool: `tools/riftdeck/capture-android-performance.py`. The connected Android 16 Mali-G52 device is authorised and shows Doom, Doom II and a Brutal Doom pack. Installing the isolated test runner returned `INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`; no benchmark or device rendering validation was run. The original APK was backed up at `build/optimisation-original-device.apk` (SHA-256 `700e99a32b20e0b9969c3d731c849260ca7bfb287815b39cba02f98ff1b4f985`), and the installed app was not replaced. Comparable cold/warm runs require the baseline APK and test runner, identical game content and settings. No performance improvement has been measured.

## Shader cache provenance and limits

The OES extension approach was informed by [sandstranger/UZDoom commit `00efb503a6df113d1dcd8b761b7a2ed50576bdc7`](https://github.com/sandstranger/UZDoom/commit/00efb503a6df113d1dcd8b761b7a2ed50576bdc7), GPL-3.0-or-later in the existing renderer files. That commit depends on its newer GLES 3 renderer and was not cherry-picked; this is an adaptation to the existing 5.0.3 GLES 2 renderer. The cache uses the existing driver/source identity, caps storage at 128 programs and 32 MiB, rejects oversized binaries, and falls back to compilation. `gles_program_binary_cache` is an opt-in diagnostic switch, disabled by default until binary restore and visual output are validated on devices. GLES 3 core support, error-path device tests, desktop validation and measured cold/warm comparisons remain open.

The shader cache worker reads and writes outside the render thread, batches updates, writes an atomic versioned file and keeps no more than 128 entries or 32 MiB of binary payload. Host warm-cache tests wait for the asynchronous load; actual startup cache-hit rate and GPU behavior have not been measured. The worker survives graphics-context recreation, while extensions and program-binary formats are detected afresh.

Incremental ARM64 debug build and APK verification passed after the async-cache and indexed-extension changes (SHA-256 `83548f7c97ebbb159039b7618ca3ecd9ae3539487c70a6c7b6f3c319a996c56d`). The full host suite passed; focused tests also cover oversized entries and unwritable cache paths. This does not validate dynamic loading, rendered output, driver interaction or performance.

GLES 3 core binary entry points and retrievable hints are now wired alongside the GLES 2 OES fallback. Host regression and capability-wiring tests passed; incremental ARM64 build and APK verification passed (SHA-256 `322ee07a63f3153b15d481e67519e8187feaa0fe487730ac436b915ecab30603`). Driver calls and graphics output remain untested.
