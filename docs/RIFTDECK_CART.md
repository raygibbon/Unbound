# Cart integration

RiftDeck provides a Cart command adapter for its existing SDL2, CMake and
Gradle Android pipeline. Cart itself does not yet provide an SDL2 Android
exporter or a general external CMake build backend; the adapter runs the
repository's build, verification and installation scripts as Cart command-test
targets. It does not use the SDL3 exporter used by Wolf3D Revive.

After checkout, create the ignored entry point once:

```sh
sh tools/riftdeck/setup-cart.sh
./build/tools/cart android run debug
```

The default Cart binary is `../cart/build/linux/cart`; set
`RIFTDECK_CART_BIN` to use another Cart executable. The default SDK location
is `~/Android/Sdk`, with NDK `27.0.12077973`; `ANDROID_HOME`,
`ANDROID_SDK_ROOT`, `ANDROID_NDK_HOME` and `ANDROID_NDK_ROOT` override those
defaults. An authorized Android device is required for install or run. Run
builds and verifies the APK, installs it with `adb install -r`, launches the
RiftDeck launcher, and follows its logcat until interrupted with Ctrl-C.
`ADB` can select an alternative adb executable and `ANDROID_SERIAL` can select
a device. The app's files and saves are retained on a compatible upgrade.

The adapter also supports `android build debug`, `android install debug`
(installs an existing APK), `android log`, and forwards other commands such as
`test` to Cart. Only debug builds are currently supported; release is rejected.

Debug APK signing is independent of native compiler optimization. By default,
native engine and CMake-based SDL/audio dependencies use RelWithDebInfo (`-O2`,
debug symbols). Set `RIFTDECK_NATIVE_PROFILE=Debug`, `Release` (`-O3`),
`RelWithDebInfo`, or `Profiling` (`-O2`, symbols and frame pointers) before
the Cart build command to select another native profile. The unstripped engine
binary remains in the engine build tree for profiling and symbolization.

## Goal
Use Cart as the developer entry point (doctor, build, android build/install/run/log, test), while preserving upstream UZDoom CMake, native dependencies, host-generated tools and Gradle packaging as appropriate. Do not translate the entire engine into Cart source lists.

## Cart work
1. Add optional SDL2 backend following the existing structured [deps.sdl3] convention (proposed [deps.sdl2], schema to be verified). Separate SDL2 and SDL3 paths, headers, libraries, Android Java glue, native targets and validation. Reject incompatible mixed backend configurations. Preserve existing SDL3/raylib behavior.
2. Audit SDL2 Android distribution/SDLActivity and supported NDK/ABI; verify actual AAR or source packaging instead of assuming SDL3 Prefab layout works. Add compile and device smoke tests.
3. Add or verify external CMake project support: explicit source/build directories, configure/build target, toolchain, ABI, API level, dependency paths and output artifacts; support host tools independently from target binaries. Preserve upstream CMake cache and diagnostics, avoid shell concatenation and generated file overwrites.
4. Allow integration of an existing Gradle project or controlled native target packaging if generated Cart Android project cannot accommodate UZDoom. Do not force a premature exporter rewrite.
5. Cart doctor validates dependency versions, SDK/NDK/JDK/Gradle/CMake, ABI, host tools and runtime libraries. Preserve existing regression tests and add SDL2 and external project tests.

## RiftDeck migration gates
- First reproduce upstream baseline using native CMake.
- Build ARM64 engine and all required libraries/resources with Android NDK; verify host tools and renderer/audio dependencies.
- Establish minimal APK with SDL2 lifecycle and Freedoom launch.
- Add Cart orchestration incrementally; compare artifacts and runtime against direct build.
- Make Cart primary only when clean checkout, APK install, launch, mod smoke test and desktop regression evidence match. If blocked, retain CMake/Gradle and document exact missing Cart capability; never report Cart migration complete without evidence.

Longer-term native Cart backend goals:
    cart doctor android
    cart android build debug
    cart android install debug
    cart android run debug
    cart android log
    cart test

No ads SDK or permissions unrelated to gameplay. Keep signing credentials outside version control.

## Current command-test workflow

Cart's existing command-test runner can orchestrate the repository scripts; this
does not yet implement a native SDL2 Android exporter or external CMake backend.
With `ANDROID_HOME` and pinned `ANDROID_NDK_HOME` set, run:

```sh
../cart/build/linux/cart test --name android-apk
../cart/build/linux/cart test --name android-verify
../cart/build/linux/cart test --name android-install
```

`android-verify` inspects an existing APK and does not install it. It checks
signature, ARM64 libraries, direct ELF dependencies, exports, engine resources,
source marker and unexpected game-archive filenames. Device execution and
runtime-loaded libraries require separate tests. `android-install` performs an
ADB data-preserving upgrade; it must target an authorized device.
