# Unbound

Unbound is an experimental Android game frontend built on the UZDoom engine. It provides a touch-oriented launcher, a content library, game packs, controller and touch configuration, and an isolated engine process. The project is under active development; the 2.0 refactor and its production acceptance work are not complete. See [refactor progress](docs/UNBOUND_REFACTOR_PROGRESS.md) for the current status and validation gaps.

Unbound does not include commercial game data. Supply game files and mods you have the right to use. Compatibility depends on the game, mod and device and has not been established for every configuration.

## Build and verify

An Android SDK with platform 36, build tools 36.0.0 and Android NDK 27.0.12077973, a JDK, CMake and native build tools are required. Set the paths to match your installation:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.0.12077973"
sh tools/riftdeck/test-host.sh
sh tools/riftdeck/build-android.sh
sh tools/riftdeck/verify-android.sh
```

The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`. The build scripts download and build pinned dependencies. Verification inspects the APK; it does not replace testing on a device. For Cart commands and build options, see [Cart integration](docs/RIFTDECK_CART.md). Release packaging and signing are not yet established.

## Data and installation

The Android application ID remains `org.riftdeck.app` for existing installations. Import game files through the launcher; retain original files and backups of important saves. An upgrade requires a compatible signing key. Uninstalling or clearing app data can delete private content and saves. See [Android installation and data](docs/ANDROID_INSTALLATION.md); portions of that historical document may describe earlier behavior.

## Upstream and licensing

Unbound includes and builds on [UZDoom](https://github.com/UZDoom/UZDoom), a continuation of ZDoom and GZDoom, and the Doom source released by id Software. We are grateful to their developers, contributors and the Doom community. See [CONTRIBUTORS](CONTRIBUTORS), the preserved [upstream README](docs/UPSTREAM_UZDOOM_README.md), [LICENSE](LICENSE), and the notices accompanying individual assets and dependencies. The UZDoom icon described in the upstream README was designed by Carlos “Cardboard Marty” Sanchez and is licensed under CC BY-SA 4.0. The engine is GPL version 3 or later; bundled components may have additional license terms.
