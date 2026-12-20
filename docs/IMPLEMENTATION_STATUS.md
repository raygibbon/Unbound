# Android implementation status

Updated 2026-12-01. The Android debug APK and playable launcher have been built
and installed on the Redmi Pad SE 8.7. The implementation and release gates
remain incomplete; historical entries below describe the state at their dates.

## Current continuation checkpoint — 2026-12-01

Tabler skin and controller visibility work is in progress; see [S00](milestones/S00_TABLER_SKIN_AND_CONTROLLER_VISIBILITY.md)
for implementation, build evidence and remaining device and usability work.

P0 Horde performance incident: the user reports smooth Hell on Earth gameplay
but an extremely slow Horde Level 3 workload and starting menu. Commit
`f1df0e395` adds selectable optimized native build profiles; the host suite and
ARM64 APK build/verification passed. A baseline CPU sample and exact APK hash,
limitations and outstanding device comparison are documented in
[R07 performance](milestones/R07_PERFORMANCE.md). The optimized APK was
installed without clearing app data; the user reports the Horde workload is
running "really well". Frame-time measurements and full gameplay, audio and
device regressions remain NOT RUN.

The checkout on `feature/android-platform` is the authoritative engine source.
The remote branch was fetched and contained no additional commits; the seven
local menu-input and diagnostic commits through `71b96c5c1` were pushed.
Cart built and verified debug APK SHA-256
`fa6f56b6f94200b6a30db9b10971779c073bdf0d368dfb14f6bcd85bcf96958e`;
the host regression suite passed, and Cart installed the APK on the tablet
without clearing app data. The user confirms the menu cursor stays still while
the tablet is untouched on this APK. Physical controller, other menu input and
gameplay regression checks remain NOT RUN.

The preceding trace recorded vertical joystick-axis menu events after touch
input had ended, while Android listed no connected physical controller. SDL2's
Android backend exposes the accelerometer as a joystick by default; the new
build disables that virtual joystick while retaining physical controllers.
The reported unattended cursor movement stopped in the user's device test.
The compatibility matrix, milestone acceptance, clean-checkout and desktop
builds, sustained performance profiling and release approval remain open.

Build-integrity continuation: commit `475d92664` validates the complete
patched stage against a fresh snapshot before reusing the stage or engine
build cache. The stage-tampering regression and full host suite passed. Cart
built and verified Android debug APK SHA-256
`8c0cb5b658f472d05df950642f0e0bebafae3ecf6df398a499736a70646e7fc4`;
this APK has not been installed or run on the device. Fresh-checkout,
incremental Android build, desktop build and runtime revision remain NOT RUN.

## Baseline and provenance

- RiftDeck branch: `feature/android-platform`; original commit and backup ref:
  `255e141490b6a42a75218ac819fe81aed5f97b09`, `backup/pre-android-platform`.
- Original repository contains a single imported commit, not upstream history.
  Official UZDoom tag `5.0.3` resolves to
  `7910df7102033fd7754a317f3254f24101135926`.
- `git diff --name-status 7910df7102033fd7754a317f3254f24101135926 255e141490b6a42a75218ac819fe81aed5f97b09`
  shows missing upstream dotfiles, CI files and
  `libraries/Translation/engine/macros.csv`, plus changes to two files under
  `libraries/ZMusic/thirdparty/adlmidi/chips/ymf262_lle/`. Preserve the imported
  tree until each difference has been reviewed and a replacement builds.
- The three requested pre-existing RiftDeck architecture documents do not exist
  in this checkout. The repository currently retains upstream UZDoom structure.
- Cart branch: `feature/sdl2-cmake-backend`, based on
  `3ec716eb8a8f6e3371598e89891139affccfbb9e` from
  `fix/sdl3-android-diag`. Existing uncommitted changes in Cart source and
  tracked build outputs were retained and not committed.
- Cart baseline used a temporary copy of the checkout, including those existing
  edits: `./build/linux/cart build && ./build/linux/cart test`. Build passed;
  tests: 7 passed, 2 failed. `targets` failed to load `libSDL3.so.0` in a
  fixture; `sdl3` failed its generated manifest SDLActivity assertion. No tests
  were disabled. The temporary copy was `/tmp/cart-baseline.GFchcP`.
- Android SDK and NDK 27.0.12077973 are present. No Android build or device test
  has been completed.

## Implemented

A standalone C17 launch-specification component validates required fields and
produces a native argument vector using UZDoom's `-iwad`, `-config`, `-savedir`
and ordered `-file` arguments. It does not launch UZDoom, validate file
contents, provide process isolation, or implement Android lifecycle handling.
The code is intentionally not wired into the upstream build yet.

Validation: `cc -std=c17 -Wall -Wextra -Werror -pedantic
-fsanitize=address,undefined -Isrc/riftdeck src/riftdeck/launch_spec.c
tests/riftdeck/test_launch_spec.c -o /tmp/riftdeck-test-launch &&
/tmp/riftdeck-test-launch` passed.

## Remaining work and continuation

C0–C5 and R0–R11 remain incomplete. First diagnose the two Cart baseline
failures in the context of its existing uncommitted changes, preserving those
changes. Then implement and test Cart SDL2/CMake support; review the complete
upstream source differences and engine dependencies; build the Android engine;
and implement the launcher, storage, controls, lifecycle, CI and device
validation. Do not claim mod compatibility or device performance without tests.

## Continuation: Wolf3D reference and Android dependency probes

Wolf3D Revive was inspected read-only. `cart.toml`, `android/java/.../Wolf3DActivity.java`, and generated `build/android/` use SDL3's AAR/Prefab, SDLActivity, a custom SAF activity, Gradle 8.7, NDK 27.0.12077973 and ARM64. Its `src/platform/touch_overlay.c`, `controller_input.c`, `virtual_input.c`, and `touch_tracker.c` are SDL3/Wolf3D-specific and marked GPL-2.0-only. Reuse requires licence and interface review; no code has been copied.

Cart commit `1507af7` selects the SDL3 static archive explicitly on GNU-style Linux toolchains; the prior `-lSDL3` selected the shared library whenever both were present. Cart commit `e06e0ba` adds initial SDL2 desktop configuration and a fixture; it does not implement SDL2 Android packaging. Android explicitly rejects SDL2 until that backend exists. `cart test` passed 10/10 locally with the pre-existing Cart edits and a small uncommitted correction in `src/export/android/tools.c`: map default `NativeActivity` to SDLActivity for the SDL3 backend while retaining custom activity support. This correction is in a file already modified before this assignment and is intentionally not committed with those unrelated edits. The Cart build regenerated its already-modified tracked `build/linux` outputs; the prior versions were not separately backed up in this turn.

`cmake -S . -B /tmp/riftdeck-host-tools -DNO_OPENAL=ON -DHAVE_VULKAN=OFF -DDYN_OPENAL=OFF` configured the host build, and `cmake --build /tmp/riftdeck-host-tools --target re2c lemon zipdir -j 4` built host generators. SDL 2.32.10 source commit `5d249570393f7a37e037abf22cd6012a4cc56a71`, downloaded as a temporary GitHub archive (SHA-256 `10f1194f8d2e4a73ca1c7c553b3189d0b68ab9ef3544e8d2a268e4429456b373`), built for ARM64 with NDK 27.0.12077973 in `/tmp/riftdeck-sdl2-android`. These are local probes, not yet reproducible repository build scripts. Cross-configuring the imported UZDoom tree with those host tools and SDL2 reached a required missing libvpx dependency; OpenAL and Vulkan were disabled for this diagnostic only, so this is not a representative playable configuration. The first configure also cached host pkg-config results; use a fresh Android build directory for subsequent attempts.

ADB listed one authorised device. No install, launch, gameplay or lifecycle test was performed. No APK has been produced. Next: finish Android libvpx, configure UZDoom afresh with target-only dependencies and the host `ImportExecutables.cmake`, compile and address actual Android source/link errors; implement Cart SDL2 Android and external CMake support. Preserve Cart's pre-existing uncommitted changes when staging future commits.

Further probe: libvpx `v1.15.2` commit `d168454ecd099805c675d4a98c66f4891373302a` built successfully for ARM64 in `/tmp/riftdeck-libvpx-build`; the downloaded source archive SHA-256 is `5f6519823db1cc67fba023dc5dcf33abcd3fbab65d7e3c6f1d8ff00917a8c1c6`. A fresh configure in `/tmp/riftdeck-android-vpx` with target SDL2, target libvpx, host generator imports, `FORCE_INTERNAL_WEBP=ON`, `FORCE_INTERNAL_BZIP2=ON`, and `PKG_CONFIG_LIBDIR=/nonexistent` now stops at ZMusic's bundled FluidSynth requiring target GLib (`libraries/ZMusic/thirdparty/fluidsynth/src/CMakeLists.txt:159`). No suitable Android GLib, Meson or Ninja was found in the inspected environment. Do not point the cross build at host GLib. Next: supply a pinned Android GLib and its target dependencies, set an Android-only pkg-config search path, then rerun the CMake configure command below and build; alternatively investigate an upstream-supported ZMusic configuration that avoids FluidSynth without removing required music functionality. The libvpx/SDL2 builds remain temporary experiments and need scripted provenance and licence review before distribution.

```sh
PKG_CONFIG_LIBDIR=/path/to/android/pkgconfig cmake -S . -B /tmp/riftdeck-android-vpx \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=24 \
  -DIMPORT_EXECUTABLES=/tmp/riftdeck-host-tools/ImportExecutables.cmake \
  -DSDL2_INCLUDE_DIR=/tmp/riftdeck-sdl2-headers \
  -DSDL2_LIBRARY=/tmp/riftdeck-sdl2-android/libSDL2.so \
  -DVPX_INCLUDE_DIR=/tmp/riftdeck-libvpx-src \
  -DVPX_LIBRARIES=/tmp/riftdeck-libvpx-build/libvpx.a \
  -DFORCE_INTERNAL_WEBP=ON -DFORCE_INTERNAL_BZIP2=ON \
  -DNO_OPENAL=ON -DDYN_OPENAL=OFF -DHAVE_VULKAN=OFF
cmake --build /tmp/riftdeck-android-vpx -j 4
```

## Android audio continuation

`origin/main` through `e3702fc3a` was merged, incorporating the three architecture documents. Cart commits `4c60607` (SDL3 manifest/launch activity selection) and `31a11a4` (real SDL2 runtime smoke) were tested locally; unrelated Cart edits remain uncommitted. The dependency build script now fetches checksum-pinned SDL2, libvpx, Open Touch FluidSynth-lite, and OpenAL Soft, and builds Android ARM64 libraries and native host generators. Its full run passed in `/tmp/riftdeck-repro-deps`. The OpenAL Soft configure detected OpenSL. See `docs/DEPENDENCIES.md` for revisions, hashes, licence notes and limitations.

The `0001-android-fluidlite.patch` staged-engine patch keeps desktop FluidSynth unchanged, and `0002-disable-posix-restart.patch` avoids Linux `fexecve` on Android. The staged FluidSynth-lite symbol check passes for 26 adapter calls; the older settings return convention is adapted. Music playback has not been tested. Initial compilation without Vulkan reached an Android `fexecve` error; the later Vulkan and OpenAL-enabled compilation is underway with Xlib disabled. `tools/riftdeck/build-android-engine.sh` stages the original imported source, applies patches and starts a target-only cross-build. It is not an APK build and requires further platform work.

FluidSynth-lite was additionally built for the Linux host in Debug mode. `tests/riftdeck/fluidlite_smoke.c` successfully created settings and a synthesizer and rendered an empty buffer; it does not load a SoundFont or establish audible MIDI playback. ARM64 ZMusic variants compiled with the staged adapter. The Vulkan-enabled engine build uses the actual target OpenAL library and has progressed into UZDoom source compilation; no executable or APK is claimed until the build finishes and is inspected.

Host MIDI synthesis check: `cc -Wall -Wextra -Werror -I/tmp/riftdeck-audiolibs/fluidsynth-lite/include tests/riftdeck/fluidlite_smoke.c /tmp/riftdeck-fluidlite-host/src/libfluidsynth.a -lm -lpthread -o /tmp/riftdeck-fluidlite-smoke && /tmp/riftdeck-fluidlite-smoke soundfont/uzdoom.sf2` passed: it loads the bundled soundfont, sends a note and checks for nonzero output samples. This is not Android playback or a digital-music test.

## ARM64 debug prototype and device observations

The staged engine now builds `libmain.so` for Android ARM64 with exported `SDL_main`, Vulkan compiled in, the FluidSynth-lite adapter, and dynamic OpenAL. `tools/riftdeck/build-android-deps.sh`, `build-android-engine.sh`, and `build-android-apk.sh` build a debug prototype; the APK script uses the existing Wolf3D Gradle 8.7 wrapper by default, or `RIFTDECK_GRADLE`. The current engine stage derives from preserved imported commit `255e141490b6a42a75218ac819fe81aed5f97b09` plus `patches/android`; it is not yet the requested upstream submodule migration.

APK: `android/app/build/outputs/apk/debug/app-debug.apk`; SHA-256 `65a06ddd6dd54223e5e170d78de351fc4f15b2d6dd9362ec3cb48827dcbef4b7`. `apksigner verify` passed. It is a debug artifact with a minimal Android file-picker IWAD import and a separate SDL game activity. It is not the finished launcher: imports run on the UI thread; mod packs, PK3 selection, touch controls, controller configuration, diagnostics export, lifecycle and repeated-launch reliability are not implemented or validated. The APK is not a release and does not include an IWAD.

The authorised device accepted debug installs. Freedoom 0.13.0 archive SHA-256 `3f9b264f3e3ce503b4fb7f6bdcb1f419d93c7b546f4df3e874dd878db9688f59` matches the published release checksum. A staged Freedoom IWAD loaded with UZDoom's PK3 files and OpenAL initialized an OpenSL device, but that run exited during graphics initialization: the device did not satisfy UZDoom's Vulkan requirements and fallback attempted desktop GL. The subsequent APK forces the existing OpenGL ES backend and showed an active game view on the device. At that point the app's IWAD hash had changed from the staged Freedoom file; it was treated as user data and left untouched. Therefore Freedoom gameplay, audible sound effects, MIDI and digital music are **not validated**. No performance measurements were taken. Vulkan remains built but was not usable on this device. Current GLES selection is a debug default, not a finished graphics-settings implementation.

Next: validate Freedoom without overwriting the user's current IWAD, test actual sound effects/MIDI/digital music and input; implement touch overlay and lifecycle handling; replace the prototype with the mod library; integrate SDL2 Android and external CMake into Cart; validate a clean reproducible stage and CI. Do not distribute the debug APK as a completed product.

The staged source has no `.git` directory, so upstream's generated `gitinfo.h` currently reports engine version `unknown` at runtime despite `src/version.h` stating 5.0.3. Fix reproducible version metadata before distribution. The observed running game view is evidence of rendering only; no controls, saves, compatibility, audible output or Freedoom gameplay were verified in that run. The device's current IWAD was left in place.

## Android reference comparison and MP3 decoder

Sandstranger’s archived multi-engine application pins its UZDoom fork at `ef666873ad690a8734f63ec9908a12c45f88f7c6`; the GitHub comparison with official 5.0.3 reports 504 commits ahead and 130 behind, so it is not a small drop-in patch. Its build uses SDL3 plus sdl2-compat, full FluidSynth with Oboe, OpenAL with Oboe, and separate libsndfile, FLAC, Vorbis, Ogg, Opus and mpg123 modules. Its engine exposes SDL_main and uses SDL lifecycle events; its code is coupled to its own application paths and rendering. The emileb and manuelsiuro sources use the OpenTouch audio family; glKarin bundles another modified ZDoom tree and dependencies. RiftDeck retains native SDL2 and its existing lightweight audio integration.

The pinned Sandstranger mpg123 fork builds for Android ARM64 using its supplied Android header (the generic header in that revision has an unmatched preprocessor directive). ZMusic now loads `libmpg123.so` on Android, and the APK packages it. On the connected device, a standalone target-native smoke test decoded a one-second MP3 into 88,200 bytes of nonzero PCM; this does not verify in-game digital music or audio output. The debug APK was rebuilt with the checked-in checksum-pinned Gradle wrapper. Cart integration, touch controls, complete lifecycle testing, optional libsndfile codecs, and Freedoom gameplay/audio validation remain unfinished.

## Base-game SAF and Redmi Pad validation

The launcher independently implements `ACTION_OPEN_DOCUMENT_TREE`, persists read access, enumerates the selected folder using `DocumentsContract`, and offers recognized DOOM.WAD, DOOM2.WAD, TNT.WAD and PLUTONIA.WAD files. It validates the IWAD signature and copies the selected file to app-private storage off the UI thread; the original is not modified. The app does not bundle game IWADs. The folder grant survived an APK reinstall in the device test. Folder discovery is case-insensitive and scans the selected directory only. Error, cancellation, lifecycle interruption and provider edge cases need broader tests.

CART's command-test targets `android-apk` and `android-install` call the repository scripts: the first builds pinned dependencies, engine, and APK, and the second invokes ADB install. They passed using CART from the adjacent checkout, NDK 27.0.12077973, and `/tmp/riftdeck-repro-deps`. This uses CART's existing supervised external-command facility; native CART SDL2 Android export and external-CMake support are still unfinished. Example:

```sh
ANDROID_HOME="$HOME/Android/Sdk" ANDROID_NDK_HOME="$HOME/Android/Sdk/ndk/27.0.12077973" \
  ../cart/build/linux/cart test --name android-apk
ANDROID_HOME="$HOME/Android/Sdk" ../cart/build/linux/cart test --name android-install
```

On the authorised Redmi Pad SE 8.7, Android 16, the SAF picker granted the Download/RiftDeck folder and showed all four game names. SHA-256 comparisons of the app-private copy against device originals confirmed the selections for Ultimate Doom, Doom II, TNT and Plutonia. Ultimate Doom showed its title and menu, entered E1M1, moved forward, turned, and fired using the on-screen controls; holding fire reduced ammunition from 50 to 47. Doom II, TNT and Plutonia each displayed their own title screens; TNT also displayed its menu. No gameplay test has yet been completed for those three titles. Screenshots containing commercial game artwork were kept only in temporary storage, not committed.

OpenAL logged successful OpenSL initialization and a 48 kHz output device. This confirms an output stream was created, not that music or sound effects were audible; listening validation is still required. The Android 16 SDL HID initialization logged a receiver-export flag exception, so physical controller support remains unverified and may be affected. The on-screen controls are a basic fixed overlay: they assume default WASD, E and mouse bindings, and do not yet provide configurable layouts, look up/down, or complete gameplay controls. Repeated activity transitions, suspend/resume, saving and switching games without stopping the engine require further testing. Vulkan was not validated on this device; GLES remains the debug default. Android Gradle Plugin 8.5.2 warns that compile SDK 36 exceeds its tested SDK. No commercial WADs were copied to this repository or embedded in the APK.

## R0 checkpoint — 2026-12-01

Active milestone: R0; independent review and acceptance remain pending. The
checkout on `feature/android-platform` is the authoritative engine source;
`build-android-engine.sh` previously compiled the archived `255e141` tree,
which omitted all later native touch changes while reporting the current Git
revision. The build now snapshots tracked and non-ignored untracked checkout
files, applies the existing ordered Android patches, embeds the source snapshot
hash in its version string, and preserves old generated stage/build directories
when the snapshot changes. Host generator builds still use the checkout. The
ZMusic `zmusic-obj` target is an INTERFACE target: its Android compile settings
propagate to the target compiling those sources; this alone is not evidence of a
link failure. Runtime behaviour and actual linkage still need verification.

Baseline before this unit: `42eac4757`; last verified commit remains that
baseline until this unit is committed. PASS: `python3
 tests/riftdeck/test_engine_stage.py` (source, patch and cache invalidation),
`test_launch_spec.c` and `test_touch_logic.c` host binaries, and `git diff
--check`. A clean Android build is running with NDK 27.0.12077973 in
`/tmp/riftdeck-campaign-deps`; log `/tmp/riftdeck-campaign-build.log`.
APK inspection, actual device execution, clean/incremental comparison, runtime
revision, JNI/ELF closure, SHA-256 and independent review: NOT RUN. The requested
`docs/milestones/`, `docs/COMPATIBILITY_MATRIX.md`, and `docs/REFERENCES.md`
are absent, including `ANDROID_REFERENCE_GATES.md`; their requirements cannot be
verified from this checkout. Next: finish the clean build, resolve any real
compile/link failure, inspect APK and run incremental build, then record exact
results before requesting independent review. No milestone is accepted.

R0 build evidence for this unit: PASS: clean dependency and ARM64 engine build
using `ANDROID_HOME=$HOME/Android/Sdk ANDROID_NDK_HOME=$HOME/Android/Sdk/ndk/27.0.12077973 RIFTDECK_DEPS_DIR=/tmp/riftdeck-campaign-deps RIFTDECK_JOBS=4 sh tools/riftdeck/build-android.sh` through engine link; `rift_touch.cpp.o` was compiled. The overall command FAILed at APK packaging because the wrapper file changed during this work to Gradle 9.7.1 while retaining the 8.7 checksum. That unrelated working-tree change was preserved. PASS: packaging separately with `RIFTDECK_GRADLE` set to the cached Gradle 8.7 binary; signature verification; APK SHA-256 `f198b2884375c89f3567d93bd66934ddf7c65d5d9a3151554590d2c16715a118`. APK contains six ARM64 engine/runtime libraries plus `libriftlaunch.so`, five engine PK3s and the engine soundfont. `llvm-readelf` identifies `libmain.so` as AArch64 and `llvm-nm` shows `SDL_main` and the launch JNI export. Direct DT_NEEDED entries of packaged libraries are either packaged or Android platform libraries; dynamically loaded libraries and runtime loading remain unverified. The engine link completed with the FluidSynth-lite configuration; audible audio is NOT RUN. The binary's generated description is `5.0.3-riftdeck-g42eac47576ae-dirty-src0951f292d2af` (snapshot captured before the concurrent wrapper edit). PASS: direct incremental `cmake --build` of that same staged tree. Full build-script incremental behavior with unchanged checkout, APK execution, device evidence, source-identification compatibility and review remain NOT RUN. ADB sees an authorized `24075RP89G`; no installation or user data change was made in this unit. Next: reconcile wrapper configuration, automate APK/ELF checks, run the full incremental entry point and validate the artifact on device without clearing or overwriting user data; independently review R0 before acceptance.

## Campaign checkpoint — 2026-12-01

Current tasks: R0 integrity and R1 imports; independent engineering continues
without milestone acceptance stops. Last verified implementation commits:
`0916e56b2` (Gradle/policy), `ea7e0de50` (WAD validation/import), and
`8c801dc57` (APK verification/snapshot). The documents missing in the prior
checkpoint are now present. Human acceptance is pending for every milestone.

| Milestone | Implementation | Engineering verification | Physical acceptance | Remaining defects |
| --- | --- | --- | --- | --- |
| R0 | IN PROGRESS | NOT RUN | NOT RUN | Complete script-level incremental and fresh-checkout tests; runtime identity/touch and dependency cache identity |
| R1 | IN PROGRESS | NOT RUN | NOT RUN | SAF lifecycle/cancellation testing, standalone packages, gameplay and saves |
| R2 | IN PROGRESS | NOT RUN | NOT RUN | Configurable complete touch controls and multitouch verification |
| R3 | IN PROGRESS | NOT RUN | NOT RUN | Android 16 HID exception, controller mapping and physical validation |
| R4 | IN PROGRESS | NOT RUN | NOT RUN | Mod catalog, profiles and compatibility |
| R5 | IN PROGRESS | NOT RUN | NOT RUN | Playback, lifecycle, scaling and Vulkan fallback |
| R6 | IN PROGRESS | NOT RUN | NOT RUN | Complete graphical pack library |
| R7 | IN PROGRESS | NOT RUN | NOT RUN | Sustained device measurements and optimization |
| R8 | IN PROGRESS | NOT RUN | NOT RUN | Cart native SDL2/external CMake integration and regression suite |
| R9 | IN PROGRESS | NOT RUN | NOT RUN | Soundfont/resource provenance, release engineering and acceptance |

Evidence: PASS `./android/gradlew --version` with Gradle 8.7; the distribution
checksum matches `https://services.gradle.org/distributions/gradle-8.7-bin.zip.sha256`.
PASS full `ANDROID_HOME=$HOME/Android/Sdk ANDROID_NDK_HOME=$HOME/Android/Sdk/ndk/27.0.12077973 RIFTDECK_DEPS_DIR=/tmp/riftdeck-campaign-deps RIFTDECK_JOBS=4 sh tools/riftdeck/build-android.sh` using the wrapper; log `/tmp/riftdeck-campaign-rerun.log`.
The staged native source hash is `0cad2fd32ddb145cb91f6aea765ad700aa3d23173a58ad4bbfdff417ae8a4d93`; the snapshot predates subsequent commits made while it compiled, so it is not evidence of a clean build of those commits. PASS APK verifier and signature, APK SHA-256 `39532856f745a29044ced65b889c58cd5959b5dab608e8b3bbe3321926ca20fa`. PASS data-preserving `adb install -r` and cold launcher start on Redmi Pad SE 8.7 Android 16. The activity later entered `GameActivity` and logged a DOOM.WAD launch; actual native revision, title, input and gameplay were not verified. No app data was cleared. PASS host staging and APK negative tests, host WAD validation/import/cancellation tests, and structural reading of locally installed Doom, Doom II, TNT, Plutonia and rerelease ID1 WADs. Structural validation does not establish native compatibility. Source files were not modified. Dynamic loading, physical inputs, gameplay and audible output are NOT RUN. Separate review found the snapshot previously hashed one read but copied a second; it now writes the bytes that were hashed. Remaining risk: dependency extraction markers are not revision-aware; do not treat dependency cache identity as verified.

Next: make dependency extraction/cache identity revision-aware, then rerun full
build and script-level incremental checks in a workspace with adequate free
space; improve standalone package handling and import lifecycle, investigate
SDL2 HID receiver registration, and continue independent R2–R9 work. No
independent human or physical milestone acceptance is claimed.

### Continued engineering evidence

PASS: clean default-directory full `tools/riftdeck/build-android.sh` with pinned
NDK and wrapper, including checksum-keyed dependency staging, native touch
compilation and patched SDL Java; then PASS: two full build-script invocations
on unchanged checkout `b6894cb41056`, the second reporting all five dependency
snapshots and engine snapshot unchanged. Logs: `/tmp/riftdeck-verified-build.log`,
`/tmp/riftdeck-current-build.log`, `/tmp/riftdeck-incremental-build.log`.
Engine snapshot `766ca7e618656e7cc9e9cb575369d3ed5a74b04ec153bb07aae02130bcb116e2`;
generated description `5.0.3-riftdeck-gb6894cb41056-src766ca7e61865`.
PASS APK signature/ARM64/DT_NEEDED/export/resource verification; APK SHA-256
`a7d5ae1595aae77ee12778be00267071f1d4d36d7c3e37ed30bd4d1d12c48aee`.
This last APK has not been installed or run on a device. An earlier APK with
the same touch and SDL patch was installed with `adb install -r`; launcher
startup passed on Redmi Android 16, but device was subsequently in active use,
so engine and controller tests were not performed. No data was cleared.
PASS: dependency checksum/cache invalidation fixture; PASS: touch menu-owner
state under ASan/UBSan, including cancellation and competing fingers; PASS:
ordered spaces and Unicode arguments through a host JNI roundtrip. These tests
do not prove physical touch, Android SDL argv or gameplay. PASS: adjacent
Cart checkout `./build/linux/cart test`, 10 passed, 0 failed; its pre-existing
uncommitted changes were retained. Commits `d00a49611` (dependency cache),
`93fa794b7` (SDL receiver), `9614a1de2` (JNI tests), `b6894cb41` (touch).
Physical acceptance and independent human review remain pending. Next: verify
USB/Bluetooth and native touch behavior on an available device, implement
standalone package and import lifecycle support, and continue R2–R9. The SDL
patch and touch changes are not full controller or touch implementations.

R1 continuation: commits `4d45f4075` and `98becdb5b` add structural
`.iwad`, `.pk3`, and `.ipk3` candidate imports, preserve Unicode filenames,
reject unsafe ZIP entry paths and bound archive metadata, and test cancellation
after a staged copy begins. UZDoom still determines whether a candidate is an
actual supported game; `.ipk7`, interactive SAF cancellation/recreation,
standalone gameplay and companion-resource handling remain NOT RUN or
unimplemented. PASS Java host fixtures including ZIP traversal; PASS Android
debug APK packaging and APK verification. The latest APK SHA-256 is
`3325d6d2dce65f632f2a70818ed01228f6d09706fed42308ff8fc4e664bf81e5`;
its native engine is from `b6894cb41056` and its launcher contains the
subsequent package-import edits. It has NOT been installed or exercised on a
device. Next: implement lifecycle-safe import and standalone package device
validation, then complete mod catalog and ordered profile integration; retain
all outstanding R0–R9/AR0–AR5 work and human/physical acceptance requirements.

R1/R4 continuation: `a2998d600` stores a persisted SAF tree URI for rescan and
requests cancellation if the launcher activity is destroyed. `9c33147a4`
adds an initial separate managed WAD/PK3/DEH/BEX mod catalog, per-game ordered
selection and selection-specific save/config directories. It checks file hashes
before launch and sends tokenized paths through JNI. UZDoom applies external
DEH/BEX patches after resource files; the adapter uses `-deh` for those patches
and preserves relative order within each category. This is a basic selector,
not complete mod packs, artwork, drag-and-drop, dependency hints, portable
profiles or compatibility certification. PASS host WAD/ZIP/patch import tests,
selection order and save-profile identity tests, ASan/UBSan launch-spec tests,
JNI mixed-mod and Unicode roundtrip, Android APK build and APK verifier.
Latest APK SHA-256 `db0e46932128f2d7595a78d2cdb713d3604f57ef329127cbd070d4de02c3235e`;
its native engine snapshot predates launcher/JNI changes, which were compiled
separately for APK packaging. Device SAF lifecycle, mod selection, native
argument delivery, actual mod gameplay, and isolated saves: NOT RUN. The
associated full engine rebuild remains NOT RUN after these changes. Independent
human acceptance remains PENDING. Next: rebuild from the current checkout,
validate WAD/PK3/DEH/BEX launch and save separation on device with authorized
fixtures, complete R2/R3 input ownership, then expand pack library and continue
R5–R9; never infer compatibility from host fixtures.

R4 continuation: `9c33147a4` adds basic ordered per-game mod selection with
separate hash-derived save/config directories, WAD/PK3 and external DEH/BEX
imports, checksum checks, and tokenized native arguments. This is not a full
mod-pack library and has not been gameplay-tested. UZDoom's command processing
loads `-file` resources before external `-deh` patches, so order is preserved
within each category rather than across the two categories. PASS host
ASan/UBSan, Java selection/import tests and JNI argument roundtrip; PASS APK
packaging. `9f1875362` adds a filename-based unexpected-game-archive APK check
with negative fixture; it does not prove the licensing of archive contents.
The APK SHA-256 from this unit is
`db0e46932128f2d7595a78d2cdb713d3604f57ef329127cbd070d4de02c3235e`.
PASS: `adb install -r` and cold launcher startup on Redmi Android 16; no app
data cleared. The device was subsequently active, so no mod selection,
controller or gameplay validation was attempted. Those tests remain NOT RUN.
Next: validate the UI and mod loading with authorized fixtures when the device
is free, complete touch/controller ownership, and continue R5–R9. Review and
physical acceptance remain pending.

R7/R8/R9 independent work: `92522b46c` adds a bounded, read-only JSONL Android
diagnostics collector with a fake-ADB regression fixture; it captures raw
memory, graphics and thermal dumps and does not establish frame pacing or
sustained performance. Device measurement remains NOT RUN. `bce97fcd0` adds
`cart test --name android-verify`; PASS with pinned NDK/SDK against the current
APK. It uses Cart's existing command-test runner, not a completed native SDL2
or external-CMake backend. `9f1875362` tests exclusion of unexpected game and
mod archive filenames; a full release licence/content audit remains NOT RUN.
Next: collect authorized device evidence when available; implement remaining
Cart backend, input controls, gameplay/lifecycle, graphics/audio and release
requirements. Physical and independent human acceptance remain pending.

R1/R2 continuation: `dbffe6202` stages engine resources with atomic
replacement; PASS host interruption and cleanup fixture and APK compile.
`535098ba2` exposes persisted opacity, control size, aim sensitivity and
visibility settings with reset; PASS bounded tokenized-argument host test and
APK compile. `1008d9641` fits control size to avoid severe overlap while sharing
geometry between drawing and hit tests; PASS ASan/UBSan geometry fixtures and
full ARM64 `tools/riftdeck/build-android.sh` (log
`/tmp/riftdeck-touch-fit-build.log`). PASS Cart `android-verify`; APK SHA-256
`c09e6e3a0a1812177f273f2f326a95904c09c3ece63d267716d9f34df8618dd5`.
The build snapshot included the uncommitted touch fix before its commit; device
execution, physical touch, controller ownership, editable layouts and safe-area
integration remain NOT RUN or incomplete. No milestone is accepted. Next:
validate settings and touch on an available device, resolve touch/controller
key ownership across buttons and analog axes, and continue R4–R9.

R2/R3 input ownership: `ee2b9c3c6` aggregates shared key edges by touch or
physical joystick instance, including SDL-generated analog-axis button events.
Touch cancellation no longer resets physical button state; focus/background
clears both, and disconnect or disable clears the relevant physical source.
PASS ASan/UBSan host ownership fixtures (overlap, duplicate release, multiple
devices and bounded capacity); PASS full ARM64 `build-android.sh` using the
uncommitted implementation snapshot (log `/tmp/riftdeck-input-ownership-build.log`),
staging/dependency/APK/metrics fixtures, and Cart `android-verify`. APK SHA-256
`8cfa011b0c69c219fbf1d32a7d9032064b2e9d8695dc2ddd58dfd9bbda870e87`.
This APK has not been installed or tested on a device. Physical controls,
analog behavior after reconnect, lifecycle and simultaneous touch/controller
acceptance are NOT RUN; no milestone is accepted. Next: test on an authorized
free device and controller, then complete layout editing, safe areas, mod-pack
management, audio/graphics and release work.

Device presentation continuation: an authorized Redmi Pad SE 8.7 running
Android 16 received a data-preserving upgrade of APK SHA-256
`35673cb589eaa81b3dc33c7f255a9f1c66878ed3c25979a359da8945d639003f`.
TNT.WAD, 18,195,736 bytes, SHA-256
`c0a9c29d023af2737953663d0e03177d9b7b7b64146c158dcc2a07f9ec18f353`,
was launched from the existing app library. Before `c76b58a85`, a device
screenshot showed controls restricted to the left side of the display. After
the fix, screenshots showed the overlay across both sides, and a single ADB
menu tap opened skill selection and reached a level. PASS: that bounded visual
and single-pointer menu observation; PASS host stale-framebuffer regression,
full ARM64 build (`/tmp/riftdeck-safearea-build.log`) and APK verification.
The SDL HID initializer appeared in the captured log without the previously
reported receiver-export exception, but no physical controller was tested.
The game activity exited before the attempted fire check; fire, movement,
full hitbox agreement, simultaneous multi-touch, level completion, save/load,
audible output, and human physical acceptance remain NOT RUN. Commercial
screenshots remain only in temporary storage and were not committed. Next:
validate controls and controller ownership on an available device, then continue
remaining R2–R9 work; no milestone is accepted.

R6 initial named packs: `06eb9f0ee` adds create/select/delete metadata for
multiple named packs per base game, retaining shared files and existing saves
when deleting metadata. Pack-specific mod selection uses a stable UUID save and
config directory even when its mod list changes; the existing default profile
mapping remains intact. PASS host selection/profile-identity tests, host suite,
Android Java/APK build and APK verification. APK SHA-256
`27fe1583e1f216e23f6a22578692eab972e5f8bfbf9f056fdb0acd09b60f6ab6`.
The APK has not been installed or device-tested. Pack editing remains limited
to mod selection; portable manifests, artwork, settings, graphical polish,
dependency hints and migration/device tests are incomplete. The base game and
all existing saves remain in app-private storage. Human and physical acceptance
are pending. Next: exercise two packs with legal fixtures, test persistence and
save isolation, implement portable import/export and continue R2–R9.

R6 manifest continuation: `f27878a33` implements a restricted version-1 TOML
pack manifest carrying the name, base SHA-256 and ordered mod SHA-256 values,
without content files or device paths. Import rejects malformed, duplicate,
oversized or invalid UTF-8 manifests and requires all referenced content to
exist before creating a new pack. PASS host parser roundtrip and rejection
fixtures, host regression suite, Android APK build and static APK verification.
APK SHA-256 `bbb7c7f7dcf54396527819e6bf99815201132179c8b42bc39da03587c47fb662`.
SAF picker, provider interruption, two-device portability and save isolation
remain NOT RUN. The reader deliberately supports only the documented emitted
TOML subset. Next: device-test import/export and pack persistence; finish
missing-dependency UX, artwork, pack settings, touch editing, audio/graphics,
performance, Cart backend and release gates. No acceptance is claimed.

R2 layout editor: `cb6065625` adds a launcher drag preview, persisted
normalized positions and default restoration, with native CVARs used by both
rendering and touch hit testing. The preview cancels a drag if another pointer
intervenes. PASS host layout token/default contract, bounds, overlap and
ownership tests, host regression suite, full ARM64 build
(`/tmp/riftdeck-layout-full-build.log`) and Cart APK verification. APK SHA-256
`c19391d8c8ab6110bd672f4c6edc880025c823cd5548e9c14d5e90bd992739d1` was
installed as a data-preserving upgrade and launcher start returned success.
Device editor drag/save/relaunch/hitbox tests, safe-area insets from Android,
physical multi-touch and controller feel remain NOT RUN. The device changed to
another foreground application during validation, so no layout settings were
modified. Next: test the editor on a free authorized device without changing
owner settings, complete physical controller and mod gameplay tests, and
continue audio, graphics, performance, Cart and release engineering. No human
or physical milestone acceptance is claimed.

R5/R6 settings continuation: `89e1cded8` adds opt-in per-pack master, effects
and music volume controls and 30/60/default frame caps, translated to bounded
tokenized UZDoom CVAR arguments. Existing engine settings are not overridden
until the user saves settings. PASS host boundary/argument tests and Android
APK compilation/verification. APK SHA-256
`ba7c844bdccb38d0d5bc5de20adee2d3b8292ededc2fe68740090b7f9676f621`.
Actual audible output, lifecycle recovery, frame pacing and device settings UI
are NOT RUN. The version-1 portable pack manifest currently carries content
identities only, not these settings. Next: validate real audio and rendering,
add portable settings and continue the remaining milestone work.

R9 release blocker found during provenance review: bundled `uzdoom.sf2` has
embedded Roland copyright metadata (SHA-256 and exact notes in
[DEPENDENCIES.md](DEPENDENCIES.md)); redistribution permission has not been
established. Upstream's licence notes also flag restrictions for parts of the
brightmaps, support and widescreen resource packages, and `BUILD_NONFREE`
defaults ON. Do not distribute the current APK publicly. Investigate rights or
licensed alternatives and implement/test a `BUILD_NONFREE=OFF` packaging path
without silently disabling required audio or graphics. Release licence audit,
corresponding source and independent acceptance remain incomplete.

R9 nonfree-disabled build: the implementation under review adds separate
`RIFTDECK_BUILD_NONFREE=OFF` native/APK staging, refuses unexpected omitted
resource packages, and accepts a build-time `RIFTDECK_SOUNDFONT` override.
PASS full ARM64 build and static APK verification (log
`/tmp/riftdeck-nonfree-off-build.log`), SHA-256
`c9b13f317c12ce4db0c601096eb04924e70f229a9e0ca083638284744850651d`.
That artifact still used the unresolved repository SoundFont and is not
release-ready. A separate packaging test used the locally installed Debian
`TimGM6mb.sf2` (SHA-256
`c5378b62028c920cb11e4803327983fee2f2cdff5dc89c708e39da417e51c854`):
PASS exact SoundFont hash in the APK, APK verifier and host FluidSynth-lite
nonzero synthesis smoke. Its Debian copyright file describes GPL-2 and credits
Tim Brechbill and David Bolton; this test does not resolve distribution or
licence-compatibility obligations. That test APK SHA-256 is
`0f37d76ee2a487607a2455da3becbca539b5ac1db498725acce97e6c7090378c`.
Audible Android playback, appearance of omitted assets, full provenance,
licence review and release acceptance remain NOT RUN. No third-party SoundFont
was copied into the repository. Next: review a suitable redistributable
SoundFont and obligations, test playback and the nonfree-disabled variant on
a device, and continue all remaining milestones.

Touch turning follow-up: slow swipe deltas now retain their fractional movement
per finger, symmetrically for both directions; the remainder resets on a new
finger contact. Host regression tests pass, including accumulation and reversal.
The ARM64 debug APK SHA-256
`4f10d0ed91070b0de264bdc5ef872583566aeb31eb0a2a299809e9f825a8fd71`
passed Android package verification and was installed as a data-preserving
update on the Redmi tablet. The reported turning problem still requires the
owner to validate actual touchscreen and physical controller gameplay; no
controller was detected during the investigation. Existing game settings for
the inspected TNT profile enabled joystick input and bound the right stick to
left and right turning. Public release and physical acceptance remain open.

Gameplay repair in progress (R1/R2/R7): device logs from the prior build show
multiple `SDL_main` invocations in one `:engine` PID, followed in one session by
`GetNumForName: PLAYPAL not found!` and later `Too many open files`. This is
observed evidence of native session reuse and failure, not proof that every
reported launch failure shares that cause. The launcher now excludes concurrent
preparation with an engine-session file lock, and the dedicated engine process
terminates after SDL shutdown; unchanged engine assets are checksum-verified
instead of rewritten. Duplicate launch taps are disabled until activity result.
The default touch stick now maps horizontal input to the right-stick yaw axis,
while Modern mode maps it to strafe; a held touch modifier provides strafe in
Classic mode. Existing settings default to Classic, and swipe remains enabled.
Host regression tests pass. Actual gameplay, startup failure diagnostics,
process handoff, and the requested 20-cycle device acceptance remain pending.

Device follow-up: Cart built snapshot
`360a2bdad0784e4182c6883bff870681dd41189ac574ca3ccba344a324917d9f`
(commit `31b851b46`), compiled `rift_touch.cpp`, and verified the ARM64 debug
APK (SHA-256 `1e1afddffcdf14adbde3785789ba722de1c8b7d960b63c9e13e34325cb53b882`).
It was installed with `adb install -r`. The device logs recorded one session
ending in PID 25917 and a subsequent game starting in PID 25994, with different
base-game hashes; the latter was observed in an active level. This demonstrates
one handoff, not 20 successful cycles or proof of touch-turn direction. The
prior logs also show a `PLAYPAL` missing error; mod WADs without a palette or
IWADINFO are now labelled as needing a base game and refused as standalone.
This heuristic does not establish compatibility for every standalone package.
The session protocol is still incomplete: there is no native READY/RUNNING
notification, bounded startup watchdog, or propagation of native fatal errors
to the launcher. Those, the automated 20-cycle harness and actual multi-touch
and controller acceptance remain open. The user was using the tablet during
validation, so no automated controls were injected into the active game.

The owner confirmed that the repaired on-screen joystick turns left and right.
A subsequent Cart build at commit `350f82047` adds native fatal-error reporting
and passed APK verification, SHA-256
`bcd1103ba6b8812e11ec37bcb3836ef72022f0830fbc48597fee1541b6a153bd`.
That newer APK has not been installed or tested because an engine session is
active on the owner's tablet. `tools/riftdeck/repeat-android-launch.py` is an
initial same-game lifecycle harness: it records session IDs, base hashes, PIDs,
startup and normal-exit evidence, plus screenshots for review. Its active-game
safety check was exercised; the full loop and console-quit mechanism have not
been validated on-device. It does not yet automate cold starts, game switching,
failed-then-valid launches, background transitions, or gameplay verification,
and no 20-cycle success is claimed. Free workspace disk was approximately
1.6 GB after preserving prior build trees.

Overlay campaign, engineering in progress: T00–T11 milestone records were
created. The first portable C17 component supplies capability-gated movement,
classic turn/modern strafe and forward run hysteresis; RiftDeck adapts its
output into existing axis and speed paths. C and C++ host tests and the full
host suite pass. New settings default to 35% opacity, with per-control size and
opacity in the existing editor; saved coordinates and preferences are retained.
The default layout has been moved away from the status bar. The renderer still
uses UZDoom's 2D framebuffer, and the portable module currently covers movement
rather than all pointer routing, rendering and platform services. The editor
preview uses approximate geometry and has no resize handles. Independent
horizontal/vertical swipe settings, floating stick, capability-driven actions,
compact combined weapon selector, native-resolution drawing, full migration
coverage, physical controller and multiscreen device evidence remain open. No
commercial-quality or milestone acceptance is claimed.

Overlay device checkpoint: APK SHA-256
`dfa619f7e115a8776213449b85acd326903f61512a3256c2c1a28099e2686c0e`
was built and installed with a data-preserving update. On the Redmi tablet the
launcher and editing dialog opened, displaying global opacity and selected
control size/opacity sliders; gameplay title/menu rendering showed the overlay.
The existing user layout was retained. The observed gameplay outlines were too
thin and the editor remains visually basic. The follow-up adds thicker outlines,
optional floating movement, and configurable vertical swipe/inversion and
right-side swipe boundary; those changes have host tests but require a new build
and device validation. The game was in use during inspection, so no further
input was injected. Gameplay running, resizing persistence, multitouch,
controller transitions, multiple screen sizes and 30/60/90/120 Hz remain NOT
RUN. The native-display-resolution renderer, shared editor geometry, complete
portable input/action core, combined weapon selector, full accessibility and
capability filtering remain unfinished.

Overlay follow-up: the portable C component now owns per-finger ownership,
floating-stick/surface selection and circle fitting in addition to movement.
The editor uses that same fitting code through a JNI bridge, with radii checked
against the runtime layout by a host contract test. Adjustable vertical swipe,
inversion and swipe-start boundary were added. The host suite and JNI geometry
tests pass. The earlier floating-stick APK (`bc44956244cbf034870aa32b365aa6d1c6a7f6d1c51d3babee9d066ae03e18d1`)
passed Android verification but was not installed; this newer ownership/geometry
revision requires its own Android build and physical validation. The full
portable action/rendering interface, native-display-resolution rendering,
capability-driven optional controls, compact weapon selector, animation and
complete device acceptance remain open.

The overlay now interpolates pressed feedback over time instead of switching
instantaneously. This is a visual-only change; refresh-rate behavior and the
resulting opacity still require Android measurement and visual review.

The shared-geometry revision was subsequently built and verified as APK SHA-256
`4247096691e37256b71b52168acb29f79b36b2ff6d9aa63e0b00b7cae8a327af`;
it has not been installed or exercised on the tablet. The editor now supports
per-control enablement and cancel-safe resets, and the full host suite passes
with those changes. Disabled controls currently retain space in circle fitting.
The preview shares circle fitting but does not yet account for all display
insets or the engine's global touch scale. A later Android build and physical
checks are still required for the latest changes.

Latest checkpoint: Cart built and verified APK SHA-256
`7b26c5a13bc2aa98a8c2d7cbdef5fe2f7d79133641c3377381b16d01d4c9dc2f`,
including per-control enablement and pressed-feedback changes. A normal Cart
install succeeded on the Redmi tablet without clearing app data; the launcher
was started successfully. Gameplay, editor interaction, running behavior,
controller input and full campaign acceptance for this APK remain NOT RUN.

Audio continuation: user reports Doom II and Brutal Doom load together with music but without weapon or character effects. The imported Brutal Doom package contains 1,118 Ogg Vorbis and 12 RIFF audio entries, while the previously packaged APK omitted ZMusic's libsndfile decoder. The saved Doom II plus mod profile has OpenAL and nonzero master, music and effect volumes. Commits `5caca26ad` and `67309e51d` add launch visibility and a pinned Android libsndfile codec chain; generated WAV, Vorbis, FLAC, Opus and MP3 tests pass on the Redmi tablet, including missing-library and invalid-input checks. In-engine loading, audibility and the complete compatibility matrix are still NOT RUN.

Four actual mod samples from combat, player, monster and world categories also decoded on the device; temporary copies were removed. APK SHA-256 `409e141c487a4e5cc45f743686162437e6d7eb3d6db900a13e6abf173e048743` was installed with Cart, preserving app data, and its launcher started. Initial Cart verification rejected valid versioned libsndfile symbols; the corrected verifier passed on the same APK. Human audible testing and game/engine audio regression remain open.

User follow-up on 2026-12-01 confirms effects and music are audible in Doom II with Brutal Doom on that APK. This is a successful audible check for that combination; the broader audio and game regression matrix remains open.

Touch context continuation: commit `8c7721ba0` replaces the old strafe modifier with a compact independent analogue bar and keeps classic stick turning. Gameplay and GUI menu pointer routing are separated, including hidden-overlay menus; automap suppresses gameplay input. The editor adds a control catalogue, and the existing hidden visibility setting is preserved while a new aim-only setting is added. The host suite passes. Android build and manual validation remain in progress; complete game-specific context identification, controller activity detection, native-resolution rendering, full catalogue, editor resize handles and physical multitouch validation remain open.

Cart built and verified APK SHA-256 `b2dbf7c4382d9e23fd934e6f4fe3cf4eb5e82eb4ee20f677426de493f169daeb` and installed it without clearing tablet data. The launcher and editor opened; the existing layout, strafe preview and control catalogue were observed. Gameplay input, menu navigation, persistence, controller transitions and multiscreen testing on this build remain NOT RUN.

User follow-up: strafing works, while the menu skull moves up and down or selects repeatedly. The root cause has not been established. Commits `cfa9f4b7f` and `e1bb0589c` add an owned digital menu controller, a disabled-by-default input trace, and a cancellation change for direct menu touches. The host suite passes. The first Android build failed due to a missing logging header; the corrected build passed Cart APK verification, SHA-256 `1b16c9ad8d9a11fb33cdc57b24124fa364bc8b159eb9b22ebb60530b2a8b0e4b`. This build is not yet installed or physically validated because a game session was active. Input tracing, ghost-input reproduction, independent menu customization, text entry and full regression remain open.

The user later reported that spontaneous cursor movement appeared to stop and exited the game. Cart installed the new APK without clearing data and started the launcher; its menu controller and ghost-input behavior have not yet been physically validated.

A follow-up audit found that the initial debug trace used engine console output rather than Android logcat. Commit `9a34390e9` directs the trace to logcat on Android and adds controller-key source information. A new APK build is in progress; diagnosis of the reported ghost input remains open.

The corrected trace APK SHA-256 `8509a37e159025ee219e9f9c0f6e5ecbcfd18e6e5b6c873d719bd3f72b3af7f7` passed Cart build/verification and was installed without clearing data. The user enabled input tracing; an untouched-menu reproduction and analysis are pending.
