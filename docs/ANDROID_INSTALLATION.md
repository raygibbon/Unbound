# Android installation and data

RiftDeck is an unfinished Android debug build, not a public release. An ARM64
Android device and game data that you have the right to use are required. The
APK does not supply Doom IWADs or third-party mods. Graphics, sound, controllers,
saves and mod compatibility still need the tests listed in
[the implementation status](IMPLEMENTATION_STATUS.md).

For a development build, configure the Android SDK and NDK 27.0.12077973, run
`sh tools/riftdeck/setup-cart.sh` once, then use
`./build/tools/cart android run debug` to build, install and launch. Run
`sh tools/riftdeck/verify-android.sh` before installing; see
[Cart integration](RIFTDECK_CART.md) for the corresponding Cart commands.
The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`.

Use the launcher to import game files through the Android document picker. The
original files remain with the document provider; RiftDeck copies selected
content into app-private storage. WAD and PK3 mods can be imported separately,
and DEH/BEX patches are applied after resource files by UZDoom. A basic
per-game ordered selector is available; it is not yet the completed pack
library. Not every game or mod is supported.

Updating an existing installation requires an APK with a compatible signing
key. A data-preserving ADB upgrade uses `adb install -r <apk>`. Do not uninstall
the existing application or clear its data to work around signing errors:
those actions can delete app-private games, settings and saves. The app does not
yet provide a complete save/profile export or a verified upgrade migration, so
retain original game files and do not rely on a debug build as the only copy of
important saves.

By default, the left stick moves forward and backward and turns left and right.
Hold the button marked with a horizontal double arrow to strafe with the stick.
You can also swipe an empty screen area to aim. In the launcher touch settings,
Modern mode changes the stick to forward/backward and strafe; turn speed, swipe
sensitivity, deadzone and button positions are adjustable.

The **Game packs** menu can export and import a small TOML manifest containing
the pack name and SHA-256 identities of the base game and ordered mods. It does
not include the content files or saves. Import requires matching files to have
already been imported; a missing hash produces an error and does not create a
partial pack. The current reader supports the version 1 format emitted by
RiftDeck, not all possible TOML syntax. Pack import/export and save isolation
still require device validation.
