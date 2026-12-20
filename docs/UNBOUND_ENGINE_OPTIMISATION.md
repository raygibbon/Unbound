# Android engine optimisation programme

Baseline: `3c61ce75b` (merged main), branch `feature/android-engine-optimisation`. Preserve SDL2, Cart, UZDoom 5.0.3 compatibility and existing application data. Device results must not be inferred from build results.

| Milestone | Status |
| --- | --- |
| P00 Baseline and selection | In progress: baseline host suite passed; base and imported-pack selection fixes and restored-selection reconciliation have host-suite and Android Java compilation coverage; the UI and asynchronous refresh paths still require device testing. Device performance capture pending. |
| P01 GLES shader cache | Implemented for Android GLES 2 with OES program binaries; host suite and incremental ARM64 integration build passed; APK verification passed (SHA-256 `c77cfe1496f19e7b300db94afb728bf94d7263e8dc26198d7291d6fc3da5b59f`). Driver/device validation and cold/warm measurements pending. |
| P02 GLES 3.x | Not implemented. |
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
