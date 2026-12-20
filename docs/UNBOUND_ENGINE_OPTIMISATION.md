# Android engine optimisation programme

Baseline: `3c61ce75b` (merged main), branch `feature/android-engine-optimisation`. Preserve SDL2, Cart, UZDoom 5.0.3 compatibility and existing application data. Device results must not be inferred from build results.

| Milestone | Status |
| --- | --- |
| P00 Baseline and selection | In progress: baseline host suite passed; base and imported-pack selection fixes pass host tests and Android Java compilation. Device performance capture pending. |
| P01 GLES shader cache | In progress: existing GLES cache is disconnected from binary load and save. |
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

Existing measurement tool: `tools/riftdeck/capture-android-performance.py`. The connected device is authorised and shows Doom, Doom II and a Brutal Doom pack; the isolated Android test runner is not installed. Comparable cold/warm runs require the baseline APK and test runner, identical game content and settings. No performance improvement has been measured.
