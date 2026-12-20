# Android dependency sources

The following pinned sources are fetched by `tools/riftdeck/build-android-deps.sh` and verified by SHA-256 before extraction. They are build inputs, not redistributed binaries. The host generators are built from the current checkout; the Android engine is built from its content-hashed staged snapshot and Android patches; target libraries use NDK 27.0.12077973 and ARM64 API 24.

| Component | Source revision | Archive SHA-256 | Licence / notes |
| --- | --- | --- | --- |
| SDL2 2.32.10 | libsdl-org/SDL `5d249570393f7a37e037abf22cd6012a4cc56a71` | `10f1194f8d2e4a73ca1c7c553b3189d0b68ab9ef3544e8d2a268e4429456b373` | zlib; shared Android library |
| libvpx 1.15.2 | webmproject/libvpx `d168454ecd099805c675d4a98c66f4891373302a` | `5f6519823db1cc67fba023dc5dcf33abcd3fbab65d7e3c6f1d8ff00917a8c1c6` | BSD-style; see upstream LICENSE and PATENTS; static |
| FluidSynth-lite | emileb/AudioLibs_OpenTouch `fd02a14049b7c34b62e94b449e0c1adcc839e459` | `7b5057fc0904de19bc86ad30a57261224c6ee9430fbd88d7a1bbb3b0c65751b2` | LGPL-2.0-or-later as stated in its source; static, distribution obligations still require review |
| mpg123 Android fork | sandstranger/MPG123-Android `4f9c9a6b20166260ea1c541ced78c8274af0e4d6` | `3b6a632708d22745f3b38ed340f92e38938b7b1de26a8b1bab9a4d26a30e4510` | LGPL-2.1; shared; Android header repairs malformed generic header |
| OpenAL Soft 1.23.1 | kcat/openal-soft `d3875f333fb6abe2f39d82caca329414871ae53b` | `395f7f3906455594e8d15df7f017d85d7f521d261c52a7756d85d6867182be51` | LGPL-2.0-or-later; shared; Android build detected OpenSL |
| libogg 1.3.5 | xiph/ogg `v1.3.5` | `f6f1b04cfa4e98b70ffe775d5e302d9c6b98541f05159af6de2d6617817ed7d6` | BSD-style; static into libsndfile |
| libvorbis 1.3.7 | xiph/vorbis `v1.3.7` | `270c76933d0934e42c5ee0a54a36280e2d87af1de3cc3e584806357e237afd13` | BSD-style; static into libsndfile |
| FLAC 1.4.3 | xiph/flac `1.4.3` | `0a4bb82a30609b606650d538a804a7b40205366ce8fc98871b0ecf3fbb0611ee` | BSD-style library; static into libsndfile |
| Opus 1.5.2 | xiph/opus `v1.5.2` | `9480e329e989f70d69886ded470c7f8cfe6c0667cc4196d4837ac9e668fb7404` | BSD-style; static into libsndfile |
| libsndfile 1.2.2 | libsndfile/libsndfile `1.2.2` | `ffe12ef8add3eaca876f04087734e6e8e029350082f3251f565fa9da55b52121` | LGPL-2.1-or-later; shared, external codec libraries static |

ZMusic's pinned source has no switch to omit its bundled FluidSynth; it also builds ADLMIDI, OPN, OPL, TiMidity and WildMIDI. The staged Android patch selects FluidSynth-lite without deleting those backends. Its library exports all 26 FluidSynth functions directly called by the adapter. Symbol presence does not prove behavioural equivalence: the patch uses the lite headers and accounts for the older settings API's success/failure return convention. Playback, soundfont handling, MIDI controls, and licence compliance for a shipped binary remain to be validated. Clang 18 reports a signed one-bit field conversion and an unused variable in this dependency; the build script leaves the warnings visible while allowing the upstream code to build. Review or correct these before release.

The Android codec build uses an isolated target prefix and pkg-config path. libsndfile handles PCM, Vorbis, FLAC and Opus; ZMusic's separate mpg123 path handles MP3. libopusfile is not used by libsndfile's Opus implementation. Android dynamic loaders use unversioned library names. `test-android-audio.sh` generates tone fixtures and checks on-device loading and nonzero decoded PCM, including negative cases. These checks do not establish audible playback through UZDoom. The APK packages the repository's `soundfont/uzdoom.sf2`; its provenance and distribution obligations remain part of the release audit. No third-party game IWAD or mod data is supplied by these scripts.

The APK uses the checked-in Gradle 8.7 wrapper, with the official distribution SHA-256 pinned in its properties; Android Gradle Plugin 8.5.2 is pinned in `android/build.gradle`. The first build needs network access to obtain Gradle and plugin dependencies. Set `RIFTDECK_GRADLE_OFFLINE=1` when those dependencies are already cached.

## Release provenance blockers

`soundfont/uzdoom.sf2` SHA-256
`a9058609b07c1f0e0c1f420e76c2e80ba78136e6173e836caab51ffb13e552f1`
contains embedded metadata `Sound Canvas Pure.sf2` and
`Copyright 1996 Roland Corporation U.S.`. The repository does not establish
redistribution permission for that data. It remains in the existing debug
build pending a provenance/licensing decision; do not distribute it as part of
a public release until rights are verified or a suitably licensed alternative
is integrated and tested. Do not infer permission from its presence upstream.

`docs/licenses/README.TXT` states that `brightmaps.pk3`, `game_support.pk3`
and `game_widescreen_gfx.pk3` contain or may contain restricted game-derived
content. The upstream `BUILD_NONFREE` option defaults to ON. A releasable
configuration needs asset-level provenance review and a tested packaging path
for `BUILD_NONFREE=OFF` or independently verified permissions. The current APK
packaging script requires all three packages, so simply changing the CMake flag
is not yet a validated release solution. These are blockers, not findings that
the debug build or every upstream asset is necessarily unlicensed.

A separate debug build path is available with `RIFTDECK_BUILD_NONFREE=OFF`.
It uses its own engine build and APK staging directories and omits upstream's
`brightmaps.pk3`, `game_widescreen_gfx.pk3` and `game_support.pk3` nonfree
inputs. Verify with the same environment setting and
`sh tools/riftdeck/verify-android.sh`. `RIFTDECK_SOUNDFONT=/path/to/file.sf2`
selects a build-time SoundFont instead of the repository default. This variant
is not automatically release-ready: soundfont rights, remaining resources,
licences and actual playback still require review. Do not treat the option
name as a licence certification.
